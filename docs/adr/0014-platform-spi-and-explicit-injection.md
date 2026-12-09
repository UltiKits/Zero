# ADR-0014: The Platform SPI is injected explicitly; bootstrap depends only on abstractions

> English summary: `bootstrap` no longer constructs platform adapters. A new `Platform` abstract
> factory in the `api` entry slice creates every port; `Zero.builder(plugin, platform)` and
> `ZeroPlugin.platform()` carry it, and the universal artifact performs the only runtime platform
> discovery — a Folia class-presence probe.

- 状态：accepted
- 日期：2026-12-09
- 决策者：maintainer / architecture owner / runtime owner
- 关联：`docs/ultikits-zero-design.md` §3.3、§3.5；ADR-0003；ADR-0006；ADR-0013；`ARCH-Z02`、`ARCH-Z03`、`ARCH-Z07`、`ARCH-Z10`、`ARCH-Z22`

## 背景

`0.4.0` 的组合根 `ZeroRuntime` 直接 `new PaperRuntimeBackend`、`new PaperTextBackend`、
`new JsonDataStore`、`new PaperCommandInstaller`、`new PaperUiBackend` 等。它位于
`ultikits-zero-distribution`，所以当时没有「bootstrap 依赖实现」的问题；但 ADR-0013 把入口与
组合根拆到独立的 `bootstrap` 模块后，这些 `new` 会迫使 `bootstrap` 依赖 `data`、`bukkit`、
`paper` 或 `folia`，直接违反「只依赖抽象」。

三条现有限制决定了实现方式：

1. `PROJECT.md` 不变量 7 禁止 `ServiceLoader`、`META-INF/services` 与项目包名的字符串字面量；
2. 重定位只改写字节码引用，`ServiceLoader` 的资源文件不会被改写，因此它在 shade 场景下不可靠；
3. 禁止全局静态注册与 `getInstance()`，所以「平台实现自己注册到 bootstrap」也不可行。

剩下的合规方案只有显式依赖倒置：让 `bootstrap` 面向一个抽象，由调用方传入具体实现。

## 决策

1. **新增 `com.ultikits.zero.api.entry.Platform`**，作为组合 SPI。它按端口创建
   `RuntimeBackend`、`Scheduler`、`TextBackend`、`DataStore`、`ConfigBinder`、
   `CommandInstaller`、`ItemRenderer`、`UiBackend`、玩家缓存清理监听器，并在 `close()` 中释放
   调度器。它放在 `api.entry`（entry 切片）而不是 `api.runtime.spi`：`Platform` 同时引用
   command/config/runtime/text/item/ui 六个切片的契约，放在任何单一业务切片都会制造切片环；
   `entry` 允许依赖全部切片，且没有切片反向依赖它。
2. **新增两个端口。** `com.ultikits.zero.api.command.spi.CommandInstaller`
   （`install(List<Object>)`/`uninstallAll()`）与 `com.ultikits.zero.api.config.spi.ConfigBinder`
   （`bind(ConfigModel, Class<?>)`）。组合根只依赖接口，`BukkitCommandInstaller` 与
   `YamlConfigBinder` 实现它们。`UiBackend` 增加 `default void shutdown()`。
3. **入口签名改为显式注入。** 删除 `Zero.builder(JavaPlugin)`；新增
   `Zero.builder(JavaPlugin, Platform)`。`ZeroPlugin` 增加
   `protected abstract Platform platform()`，在 `onEnable` 中调用一次并把结果交给 builder。
   `Platform`、`CommandInstaller`、`ConfigBinder` 都是 experimental、`@since 0.5.0`。
4. **平台实现与入口。** `paper` 模块提供
   `com.ultikits.zero.platform.paper.PaperPlatform`（可接收显式 `RuntimeBackend`）；
   `folia` 模块提供 `com.ultikits.zero.platform.folia.FoliaPlatform`，内部组合
   `PaperPlatform(plugin, new FoliaRuntimeBackend(plugin))` 并只替换调度与全局线程判定；
   `distributions/distribution-universal` 提供
   `com.ultikits.zero.platform.universal.UniversalPlatform.create(plugin)`。
5. **唯一运行时探测。** `UniversalPlatform` 用
   `Class.forName("io.papermc.paper.threadedregions.RegionizedServer")` 判断 Folia。该字面量不属于
   `com.ultikits.zero` 命名空间，不触发 `ARCH-Z10` 的包名字面量禁令，也不会被 shade 重定位；
   它是库中唯一的平台探测，其他选择全部显式。
6. **强制 bootstrap 的抽象依赖。** `bootstrap` 的 **compile** 依赖只允许 `kernel`、`api` 与
   provided 的 `paper-api`；Enforcer、`DependencyPolicyTest` 与新增 ArchUnit 规则 `ARCH-Z22` 三重
   检查。组合根的端到端测试（MockBukkit + demo 组件）放在 `bootstrap` 自己的 test scope，通过
   **test-only** 的 `paper` 依赖获得真实平台装配；这个边不进入产物、不进入 compile 依赖树，CI 的
   bootstrap lane 用 `-Dscope=compile` 断言。
7. **平台入口公共类型进入 API 索引。** `ApiIndex` 允许
   `platform.paper`、`platform.folia`、`platform.universal` 三个精确包中的公共类型，并记录为
   `layer=platform`、`slice=entry`；其他平台层公共类型仍然失败。组合根对 `.internal` 的豁免从
   `bootstrap` 扩展到这三个入口包（`ARCH-Z03`）。
8. **规则预算从 26 提高到 27。** 新增 `ARCH-Z22`（bootstrap 无实现依赖），owner 为 entry。
   ADR-0003 第 3 条同步修订：`JavaPlugin` 除了根入口外，也允许出现在平台入口的构造函数中。

## 后果

- 正面：`bootstrap` 的 classpath 上不再出现任何实现模块，新增平台不需要修改组合根。
- 正面：入口显式，测试可以用真实平台或测试替身；不存在隐藏的全局注册或启动顺序耦合。
- 正面：切片环被消除：`Platform` 位于 entry，command/config/runtime 之间不再经由它形成环。
- 负面：`Zero.builder` 与 `ZeroPlugin` 是破坏性签名变更；消费者必须声明平台。
- 负面：平台入口公共类进入 API 索引，公共类型预算从 66 增长到 72。
- 负面：`bootstrap` 的测试需要一条 test-only 的 `paper` 依赖；它不会进入 compile 类路径或产物，
    但评审需要确认它没有变成 compile 依赖。
- 负面：`UniversalPlatform` 依赖一个服务端类名；Folia 基线升级时必须复核该标记类仍然存在。
- 负面：组合根对三个入口包的 `.internal` 豁免扩大，评审需要防止适配器绕过端口直接调用组合根。

## 替代方案

- **`ServiceLoader` 发现平台。** 违反 `ARCH-Z10`；重定位不会改写资源文件，shade 后不可靠。
- **在 `Zero` 里用反射加载 `PaperPlatform`。** 需要项目包名字面量或资源地图，违反不变量 7，且
  把实现知识放回 bootstrap。
- **全局静态注册（`ZeroPlatform.register(...)`）。** 违反「无静态可变状态」，且多插件/双实例场景
  会串平台。
- **不拆分 `Platform`，直接把工厂方法放进各业务切片。** 需要多个注入参数穿过 `ZeroBuilder`，
  入口签名会膨胀成第二个 `utils`，并且仍然需要 bootstrap 认识这些工厂。
- **保留 `Zero.builder(plugin)` 并在每个产物里生成同名入口。** 消费者切换产物时要改 import，
  且没有解决「bootstrap 不依赖实现」的核心问题。

## 复核日期

2027-06-30（与 Folia/Paper 基线升级同步：复核入口签名、`ARCH-Z22` 是否仍然非空、以及三个平台
入口公共类型是否值得提升为 `provisional`）。
