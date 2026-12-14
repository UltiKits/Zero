# ADR-0016: `ZeroPlugin` 默认扫描插件主类包，`configure(...)` 变为可选

> English summary: `ZeroPlugin.configure(...)` becomes a concrete no-op and the package of the plugin
> main class declared in `plugin.yml` is scanned by default; explicit `scan(...)` prefixes stay
> additive and duplicate prefixes are de-duplicated.

> 后续变更：ADR-0019 取代了本 ADR 中「`ZeroBuilder` 必须至少 scan 一次」的约束；默认扫描的决定继续有效。

- 状态：accepted
- 日期：2026-12-09
- 决策者：maintainer / entry owner
- 关联：`docs/ultikits-zero-design.md` §5.2；ADR-0015；ADR-0019；`ARCH-Z07`

## 背景

`0.5.0` 的 `ZeroPlugin` 把 `configure(ZeroBuilder)` 声明为抽象方法，并要求至少调用一次 `scan(...)`；
`ZeroBuilder.enable()` 在没有前缀时抛 `IllegalStateException`。但扫描前缀几乎总是插件主类自己的包，
`messages`/`data`/`localeFallback` 也已经分别默认 `messages`、`data`、`Locale.US`。结果是每个插件都重复
同一段样板，quickstart 里还必须把 `scan("com.example.myplugin")` 标注为 "required"。

扫描器的约束没有变化：它只读插件自己的 JAR，按包前缀匹配，不扫描服务端 classpath 或依赖 JAR；因此从
插件描述里推导默认前缀不会扩大扫描范围到库或服务端。

## 决策

1. `ZeroPlugin.configure(ZeroBuilder)` 改为具体空方法；它仍然在 `onEnable` 中调用，子类按需覆写。
2. `onEnable` 在 `configure` 之前注册默认前缀：取 `getDescription().getMain()`（即 `plugin.yml` 的
   `main`）的包名；主类在默认包时跳过。使用声明的 main class 而不是 `getClass()`，因为测试框架/其他 agent
   可能用生成的子类暴露插件（`ZeroRuntime.pluginLocation()` 已经处理同类情况）。
3. 默认前缀与显式前缀并存，`ZeroBuilder.scan(String)` 已经对重复前缀去重；`configure` 里追加的兄弟包
   前缀仍然生效。
4. 不新增 `scanPackage()` 之类的覆写钩子。默认扫描只会发现插件自己 JAR 中带 `@Component`/`@Command`/
   `@ConfigFile` 的类，没有真实的"排除自己包"需求；未来若出现，再按新 API 流程添加。
5. 默认包（unnamed package）的主类无法推导前缀，仍须在 `configure` 中显式 `scan(...)`；`ZeroBuilder`
   的 "scan is required" 错误保持。
6. 行为是增量而非替换：已有的 `configure` 覆写与显式 `scan(...)` 调用继续编译并工作；新发现的注解类只可能
   来自插件主类包，不会越过 JAR 边界。

## 后果

- 正面：最小插件类不再需要 `configure`，可以写成
  `extends ZeroPlugin implements UniversalPlatform {}`（配合 ADR-0015）。
- 正面：默认前缀来自插件描述而非常规运行期类型，测试框架生成的子类不会改变扫描包。
- 正面：与 `messages`/`data`/`Locale.US` 的既有默认值一致，quickstart 只需要说明"默认值 + 增量"。
- 负面：已有插件如果刻意只扫描主类包之外的包，现在会额外发现主类包中的注解类；这是增量行为，写进
  `docs/deprecation.md` 与 release notes。
- 负面：没有排除机制；如需 opt-out 只能后续新增 API。
- 负面：unnamed package 的主类仍需显式扫描，文档需要保留边界说明。

## 替代方案

- **保留抽象 `configure` 并在其中默认 `scan`**：仍然强迫子类覆写，不能达到零样板。
- **`scanPackage()` 覆写钩子**：新增 protected API 与 `@since`，但没有真实 opt-out 需求，延后。
- **反射检查子类是否覆写 `configure` 来决定是否自动扫描**：行为依赖实现细节，且覆写用于其他配置时
  会失去默认扫描，违反"增量"目标。
- **扫描整个插件 JAR 而不指定前缀**：扩大发现范围、失去"只扫自己的包"的明确边界，也改变诊断信息。

## 复核日期

2027-06-30（与 ADR-0015 同步：确认是否出现需要 `scanPackage()` opt-out 的真实消费者，以及默认扫描在
测试框架/agent 场景下的边界是否仍然成立）。
