# ADR-0019: Progressive adoption — opt-in declarations and lazily activated slices

> English summary: `ZeroBuilder.scan(...)` becomes optional, `command`/`component`/`config`
> declarations let a plain `JavaPlugin` grow one class at a time, and the composition root creates a
> service only when a declaration injects it or the plugin first uses it. `ZeroPlugin` stays the
> full-lifecycle tier.

- 状态：accepted
- 日期：2026-12-10
- 决策者：maintainer / architecture owner / entry owner
- 关联：`docs/ultikits-zero-design.md` §1.1、§1.2、§2、§5.2；ADR-0014；ADR-0015；ADR-0016；ADR-0018；`ARCH-Z14`、`ARCH-Z22`

## 背景

Zero 一直宣称自己是“库不是框架”，但 0.7.0 的接入路径只有两条：继承 `ZeroPlugin`，或者手写
`Zero.builder(plugin, platform).scan(...).enable()`。两条路径都要求**一次接管整个插件**：

1. `ZeroBuilder#enable` 在 `scanPrefixes` 为空时直接抛
   `IllegalStateException("...scan(packagePrefix) is required")`，因此普通 `JavaPlugin` 无法零声明启动；
2. `ZeroRuntime#enable` 不论声明多少，都会创建 messages、item renderer、UI、selection、data
   store、signal scope，并注册对应监听器。只想用一个消息门面的插件也要打开数据目录锁、注册 UI
   监听器；
3. `Zero#config(Class)` 只能返回激活时扫描到的模型，激活后新增配置没有受支持的路径；
4. 熟悉 Vue 的插件作者期待的是“先在一个命令上试用，再扩到一个包，最后交给框架”的路径，而不是
   在第一个提交里改写插件主类和 `onEnable`/`onDisable`。

ADR-0016 做出的默认扫描决定仍然正确：`ZeroPlugin` 一级应当零配置。本 ADR 只改变“进入 Zero 的
最低门槛”和“服务何时创建”，不改层、切片、模块或端口拓扑。

## 决策

1. **`scan` 变为可选。** `ZeroBuilder#enable` 允许没有扫描前缀、也没有显式声明；此时创建一个
   只有容器和调度器、服务全部按需启动的实例。删除 “scan is required” 错误；这是对 ADR-0016
   第 5 条的局部取代，默认扫描本身继续保留。
2. **新增三个显式声明方法。** `ZeroBuilder.command(Class<?>)`、`component(Class<?>)`、
   `config(Class<? extends ConfigModel>)` 各声明一个类，分别要求 `@Command`、`@Component`/
   `@Service`、`@ConfigFile`。未带注解时在 builder 调用点立即抛 `IllegalArgumentException`；
   形状校验（顶层、具体类、构造器、重复路由等）仍在激活期由 `ComponentScanner` 与容器聚合。
   显式清单和扫描结果按类名求并集，重复声明是 no-op，因此“先显式声明、后加 `scan`”不会重复安装
   命令或创建两个组件。
3. **按需激活切片。** 新增包私有 `ZeroServices` 作为惰性服务持有者；新增包内 `ZeroDeclarations`
   合并声明；`ZeroRuntime` 只在声明需要时创建服务。容器新增
   `registerSupplier(Class<?>, Supplier<?>)`：外部 bean 按声明类型匹配，首次被注入时才求值一次；
   未被注入的服务永不创建。`Messages`、`ItemRenderer`、`SelectionService`、`UiService`、
   `DataStore`、`SignalScope` 都以供应器注册，组件构造函数只拉取它真正声明依赖的切片。
4. **首次创建线程契约。** `ui()` 与 `dataStore()` 创建服务端状态（监听器、数据目录锁），首次调用
   必须是全局线程，否则 `ZERO-5001`；按需 `config(Class)` 绑定同理。`messages()`、`items()`、
   `selection()`、`signals()` 允许调用线程创建。关闭开始后（`markClosing()`）未创建的可关闭服务
   拒绝创建，返回 `ZERO-5002`，避免监听器或作用域泄漏到 `close()` 之后。
5. **普通 `JavaPlugin` 入口。** 新增 `Zero.builder(JavaPlugin)`：插件类实现
   `UniversalPlatform`/`PaperPlatform`/`FoliaPlatform`（它们都扩展 `PlatformFactory`）时解析平台；
   否则抛出与 `ZeroPlugin#platform()` 相同的清晰错误。两参数 `builder(plugin, platform)` 继续保留
   给自定义平台和测试替身。没有 `ServiceLoader`、没有全局注册、没有静态单例，符合不变量 5 和 7。
6. **按需配置绑定。** `Zero#config(T)` 对激活时未发现的 `@ConfigFile` 在全局线程创建、绑定、注册
   到容器，并加入 `ZeroRuntime` 的已绑定表；`Zero.reload()` 覆盖这些模型。由组件构造注入的配置
   仍必须在激活前通过 `scan` 或 `builder.config(...)` 声明，否则按现有 missing-dependency 错误
   处理。
7. **`ZeroPlugin` 语义不变。** 它仍是全托管一级：扫描主类包、自动开关实例。惰性创建只影响
   “未被声明或未被访问的切片”，因此已有项目行为不变。
8. **不新增公共类型。** 新增的 `ZeroSettings`、`ZeroDeclarations`、`ZeroServices` 全部位于
   `com.ultikits.zero.bootstrap.internal`，不进入 API 索引；公共类型预算保持 90/100。新增方法均带
   `@since 0.8.0`，没有删除或签名变更。

## 后果

- 正面：普通 `JavaPlugin implements UniversalPlatform` 可以用
  `Zero.builder(this).command(ShopCommand.class).enable()` 起步，不需要改继承、不需要手写平台。
- 正面：只读消息、只用 signal、只用 data 的插件不会再创建其他切片；启动成本与接入面积成正比。
- 正面：显式声明与扫描共享同一套校验、注入、监听、调度、关闭路径；扩大控制范围只是增加声明。
- 正面：容器供应器让 `@Autowired DataStore` 与 `zero.data(...)` 走同一条惰性路径，不需要在组合根
  里为每个切片写“是否使用”的启发式判断。
- 负面：平台 factory 的调用时机从“激活期一次”变为“首次需要时”，自定义 `Platform` 必须能在
  激活后创建适配器；UI/data/config 的首次创建被限制在全局线程，文档与适配器都要遵守。
- 负面：`ZeroServices` 的惰性创建使用 `synchronized`；accessor 首次调用会有一次锁竞争，稳态调用
  只是一次空检查。相对启动期节省的 I/O 这是接受的开销。
- 负面：按需配置会改变容器的外部 bean 表；失败时模型已由容器托管但未进入已绑定表，关闭时会收到
  `@PreDestroy`，需要在文档中说明。
- 负面：`ZeroBuilder` 增加三个公共方法、`Zero` 增加一个重载；API 面变宽，但没有新增类型，类型
  预算和分层不变。
- 负面：`enable()` 不再因缺少 scan 提前失败，一个“以为自己在扫描、其实没写前缀”的调用会变成空
  实例。缓解：文档把“零声明实例”写成显式能力，日志保留 `Scanned 0 classes` 计数。

## 替代方案

1. **新增根类型 `ZeroCore`/`ZeroProgressive` 作为第 0 级入口。** 需要打破“根包恰好三个类型”的
   不变量、修改 `ArchitectureRules.rootPackageContainsOnlyEntryTypes` 并增加类型预算；而
   `Zero` 已经能承载同一职责。拒绝。
2. **每个切片提供静态工厂（`Messages.of(plugin)`、`Commands.install(plugin, instance)`）。** 这会
   复制平台装配、隐藏生命周期，并让 `close()` 无法统一回收；没有平台 factory 的普通插件仍然拿不到
   `TextBackend`/`CommandInstaller`。拒绝。
3. **用 `ZeroFeature` 枚举或 builder 开关显式选择切片。** 需要用户预测自己会用哪些切片，且组件
   注入的间接依赖仍可能漏配；增加了公共类型与配置负担。按声明和实际使用惰性创建更贴近 Vue 的
   渐进式语义。拒绝。
4. **保持全量急切激活，只放宽 scan 必填。** 能让普通插件启动，但命令插件仍会打开数据目录、注册
   UI 监听器，违背“从很小局部开始”的目标。拒绝。
5. **让 `ZeroPlugin` 也默认惰性扫描。** 扫描是发现声明的唯一来源，不能惰性；`ZeroPlugin` 的全托管
   语义保持不变。拒绝。

## 复核日期

2027-06-10（下一 minor 或 1.0 前复核；重点检查平台 factory 时机、首次创建线程契约与 type budget）。
