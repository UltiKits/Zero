# ADR-0015: 平台入口改为接口，插件用 `implements` 声明平台

> English summary: `UniversalPlatform`, `PaperPlatform` and `FoliaPlatform` become plugin entry
> interfaces that extend the new `api.entry.PlatformFactory`; `ZeroPlugin` resolves the implemented
> entry, static factories replace the removed public constructors, and `bootstrap` keeps depending
> only on abstractions.

- 状态：accepted
- 日期：2026-12-09
- 决策者：maintainer / entry owner
- 关联：`docs/ultikits-zero-design.md` §2.4、§5.2；ADR-0003；ADR-0014；`ARCH-Z02`、`ARCH-Z07`、`ARCH-Z10`、`ARCH-Z22`

## 背景

`0.5.0` 的平台入口是三个 `final class`：`PaperPlatform`/`FoliaPlatform` 提供构造器，
`UniversalPlatform` 提供静态 `create(JavaPlugin)`。插件作者必须在 `ZeroPlugin` 子类里覆写
`protected Platform platform()`，quickstart 因此长期展示两个必须覆写的方法：

```java
public final class MyPlugin extends ZeroPlugin {
    @Override protected Platform platform() { return UniversalPlatform.create(this); }
    @Override protected void configure(ZeroBuilder builder) { builder.scan("com.example.myplugin"); }
}
```

用户提出的目标是让插件类写成 `implements XxxPlatform`。Java 的 `implements` 只能用于接口，所以这要求
入口类型从 class 变为 interface。可行性的边界由三条既有约束决定：

1. `bootstrap` 的 compile classpath 不能出现任何实现模块（ADR-0014、`ARCH-Z22`），所以
   `ZeroPlugin` 不能直接引用 `PaperPlatform`/`FoliaPlatform`/`UniversalPlatform`；
2. 不变量 5/7 禁止反射查找实现、`ServiceLoader`、静态注册表与项目包名字面量；
3. `platform.*` 包不能反向依赖 `bootstrap.ZeroPlugin`（层方向 `bootstrap → platform → api → kernel`）。

因此入口接口必须落在一个 `bootstrap` 能看见、但只属于 `api` 的中性类型上；由插件类自身携带平台。

## 决策

1. **新增 `com.ultikits.zero.api.entry.PlatformFactory`**：
   ```java
   @FunctionalInterface
   public interface PlatformFactory {
       Platform create();
   }
   ```
   方法无参数，避免把 `JavaPlugin` 引入 `api.*` 公共签名（`PlatformTypeAllowlistTest` 的
   `org.bukkit.plugin.Plugin` 白名单不含 `JavaPlugin`）；`(JavaPlugin) this` 的转换只发生在平台入口包内。
2. **三个入口类型改为接口**，均 `extends PlatformFactory` 并提供 `default Platform create()`：
   `PaperPlatform` 额外提供 `create(JavaPlugin)` 与 `create(JavaPlugin, RuntimeBackend)`，
   `FoliaPlatform` 提供 `create(JavaPlugin)`，`UniversalPlatform` 保留原有 `create(JavaPlugin)`。
   原实现移入同包 package-private 类（`PaperPlatformImplementation`、`FoliaPlatformImplementation`、
   `UniversalPlatforms`），公共包不新增实现类。
3. **`ZeroPlugin.platform()` 从抽象方法改为具体方法**：默认执行
   `this instanceof PlatformFactory factory ? factory.create() : throw new IllegalStateException(...)`。
   仍可覆写，用于自定义 `Platform`、测试替身或手写生命周期；现有覆写源码兼容。
4. **`ZeroPlugin.configure(...)` 同时变为可选**（由 ADR-0016 记录默认扫描），因此最小插件类为
   `extends ZeroPlugin implements XxxPlatform {}`，零方法。
5. **`UniversalPlatform` 的 Folia class-presence 探测移到 `UniversalPlatforms`**，仍是库中唯一的运行时
   平台探测；`bootstrap` 不新增任何探测、反射或静态状态。
6. **入口公共类型仍在三个 `platform.*` 入口包内**，`kind` 从 `class` 变为 `interface`，API 索引重新生成；
   新增的顶层类型只有 `PlatformFactory` 一个（72 → 73 / 100）。三个入口类型保留 `@since 0.5.0`，
   新增成员标注 `@since 0.6.0`。
7. **破坏性变更进入台账**：删除 `PaperPlatform(JavaPlugin)`、`PaperPlatform(JavaPlugin, RuntimeBackend)`、
   `FoliaPlatform(JavaPlugin)` 公共构造器；迁移方式是 `implements XxxPlatform` 或静态工厂。二进制不兼容，
   消费者需要重编译（0.x 不承诺二进制兼容）。

## 后果

- 正面：插件类只声明类型即可获得平台，"恰好一个产物 / 一个入口"由类型系统表达；quickstart 从"两个必须
  覆写的方法"缩短为一行 `implements`。
- 正面：不改变层、切片、模块拓扑和 `bootstrap` 的抽象依赖；没有反射、`ServiceLoader`、静态注册表或
  项目包名字面量。
- 正面：`Zero.builder(plugin, Platform)` 的手写生命周期仍可用；`UniversalPlatform.create(this)` 源码不变。
- 负面：三个入口类型的 `kind` 变化与构造器删除是破坏性变更；已编译的插件需要重编译。
- 负面："未声明平台"从编译错误变成 `onEnable` 的运行期 `IllegalStateException`。错误信息会列出三个入口
  类型，并由 `ZeroPluginLifecycleTest#missingPlatformFailsWithAClearMessage` 覆盖。
- 负面：插件类同时实现两个入口接口时，两个 `default create()` 的签名相同，编译器会要求显式覆写；
  文档把它表述为"恰好一个产物"的强制检查。
- 中性：`PlatformFactory` 是函数式接口，自定义平台可以直接实现它，而不必依赖某个产物入口。

## 替代方案

- **每个产物一个 `XxxPlugin` 基类**（`class MyPlugin extends UniversalPlugin`）：需要把基类放在
  `platform.*` 包，而它必须继承 `bootstrap.ZeroPlugin`，形成 platform → bootstrap 反向边，违反
  `ARCH-Z02`。放在新层则需要改变层模型与规则预算，代价高于接口化。
- **注解 `@Platform(UniversalPlatform.class)` 或反射实例化**：违反不变量 5/7 与 ADR-0014 的
  "唯一运行时探测"约束。
- **`ServiceLoader`/`META-INF/services` 发现平台**：shade 重定位不会改写资源文件，ADR-0014 已否决。
- **保留 class，新增 `UniversalPlatform.Entry` 嵌套接口**：不满足 `implements XxxPlatform` 的直观形式，
  且引入两套并行入口。
- **让插件实现 `java.util.function.Supplier<Platform>`**：不新增类型，但把通用 JDK 类型当作 SPI，
  误判与可读性都更差。
- **保留入口 class，只把 `configure` 变可选**：只能省掉一次扫描，平台覆写仍在，未达到用户目标。

## 复核日期

2027-06-30（与 ADR-0014 的复核同步：确认三个入口接口仍值得保留、`PlatformFactory` 是否仍需要一个独立
顶层类型，以及 Paper/Folia 基线升级后 `UniversalPlatforms` 的探测类是否仍然存在）。
