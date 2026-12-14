# ADR-0018: Add a scoped signal API on top of the container

> English summary: `0.7.0` adds a scope-owned signal graph (`Signal`, `ReadOnlySignal`, `Ref`,
> `Subscription`, `SignalScope`, `AsyncSignal`, `AsyncValue`) in the `runtime` slice behind
> `Zero#signals()`; the container keeps object identity and injection, the graph adds reactive state,
> and the graph is confined to the server global thread.

- 状态：accepted
- 日期：2026-12-10
- 决策者：architecture owner / runtime owner
- 关联：`docs/ultikits-zero-design.md` §3.5、§5.3；ADR-0012；ADR-0017；`ARCH-Z06`；`ARCH-Z07`；`ARCH-Z15`

## 背景

容器已经完整覆盖对象创建、构造器注入、单例、生命周期、诊断和释放，但它明确不负责可变状态、状态
变更通知、派生计算、依赖追踪和异步状态转换。`0.6.0` 的选择 API 证明了「契约放在 `api.runtime.*`、
实现放在同切片 `.internal`、由组合根注入」这条路径可行，也证明了消费方需要更细的线程契约（
`ZERO-5005`）。

与此同时，仓库的四条硬约束决定了实现方式：

1. `ThreadLocal` 被 `SourceRulesTest` 禁止，静态可变状态被 `ARCH-Z06` 禁止，因此不能照搬 Riverpod
   依赖 zone 的隐式追踪；
2. 图必须能在 kernel 之外运行，异步只能复用 `Scheduler`，不能自建线程或执行器；
3. 八切片、十模块、八个端口是既有不变量，新增能力不应为此扩拓扑；
4. 公共类型预算只剩 17（83/100），新 API 必须收敛。

## 决策

1. **新增 `api.runtime.signal` 包，归属 `runtime` 切片。** 不新增第九个切片、不新增模块、不新增
   端口；`SignalScope` 与 `SelectionService` 一样是组合根创建并注册的服务。公共顶层类型恰好 7 个：
   `Signal`、`ReadOnlySignal`、`Ref`、`Subscription`、`SignalScope`、`AsyncSignal`、`AsyncValue`；
   `AsyncValue` 的 `Loading`/`Data`/`Error` 与 `SignalScope.Failure` 是嵌套类型，预算仍为 **90/100**。
2. **职责边界：容器管对象，Signal 管状态。** 组件仍是唯一的对象身份；Signal 图不构造 Bean、不做
   service locator、不引入子容器。`computed` 是惰性记忆化的派生节点，可在其中通过 `Ref.onDispose`
   释放自己创建的资源；`fork()` 为每个子作用域提供一组独立的节点（factory 语义）。依赖注入仍从
   组件构造器进入，Signal 只消费注入后的依赖。
3. **主线程约束。** 写、computed 求值、effect、scope 操作要求 GLOBAL，否则 `ZERO-4202`；`state`
   信号允许跨线程快照读，`computed` 不允许。异步 loader 经 `Scheduler.runAsync` 在 ASYNC 执行，
   结果经 `Scheduler.sync` 回 GLOBAL；库内不创建线程或执行器。
4. **无 ThreadLocal 的自动依赖追踪。** 每个根 scope 创建一个 `SignalEngine`，由整棵 scope 树共享：
   求值栈、失效队列、批处理深度和 effect dispatch 都在这里。图只允许在全局线程变更，因此 `get()`
   在求值栈非空且当前线程是全局线程时记录依赖；`Ref.watch` 是同一记录的显式形式，并校验可见性
   （同 scope 或祖先 scope），`peek()` 不记录。子 scope 可以依赖祖先，因为祖先一定比子活得久；
   父、兄弟、后代依赖一律拒绝（`ZERO-4201`），否则父/兄弟可能持有悬空边。共享栈同时消除了跨
   scope 求值的半刷新问题：一次传播把整张图的依赖标记完，再统一 flush。
5. **推失效、拉求值。** 写相等则短路；否则标记传递 dependents 为 dirty 并把 effect 入队，读取时
   才重算（无 glitch）。effect 在最外层写或 `batch` 结束时同步 flush，去重并按创建序执行；100 轮
   仍未收敛则上报 `ZERO-4206` 并停止本轮。
6. **生命周期显式。** `Ref.onDispose`（重算前 + 释放时，LIFO）→ `Subscription.dispose` →
   `scope.close()`（子 scope → 本 scope 节点逆序 → `onClose` 回调逆序，失败上报 `ZERO-4207` 并聚合
   返回）。`SignalScope` 实现 `AutoCloseable`，子 scope 可放进 try-with-resources；`@PlayerCache`
   对实现 `AutoCloseable` 的 map 值/键在清理时自动关闭，因此每玩家 `SignalScope` 不再需要手写退出
   监听器。`Zero.close()` 在容器 `@PreDestroy` 之后释放根 scope，因此关闭期间组件仍可读写状态。
   关闭后使用 → `ZERO-4203`；求值中写 computed、建节点、关闭或释放订阅 → `ZERO-4204`。
7. **异步状态是数据，不是异常。** `AsyncValue` 表达 `Loading(previous)` / `Data` / `Error(cause,
   previous)`；`refresh()` 保留旧值并作废旧 token，关闭停止投递。异步状态转换不占用错误码。
8. **错误码使用 42xx 子段**（`ZERO-4201`–`ZERO-4207`），不新增 6xxx 段；目录段落扩展为
   “container and reactive state”。不新增规则编号：`ARCH-Z06`、`THREAD_LOCAL` 扫描与新增测试共同
   覆盖本决策的约束。
9. **版本与文档。** 本次变更按 `0.7.0` 落地：公共 API 标 `@since 0.7.0`，包状态 experimental；
   配套新增 `ConfigModel.onBound()`（首次绑定后运行一次，让配置驱动的信号启动即正确）与
   `@PlayerCache` 的 `AutoCloseable` 清理；ADR、`COMPATIBILITY.md` §2.6、error catalog、quickstart、
   cookbook、发布说明与生成式 API 索引同步更新。

## 后果

- 正面：容器不膨胀，状态层可独立测试（api 模块无服务器测试、kernel 车道不受影响）；作用域树让
  per-player/per-match 状态有确定的释放边界；线程契约与 Selection API 一致，避免 Bukkit 跨线程
  访问的常见错误。
- 正面：`computed` 的 lazy/memoized 语义同时覆盖「派生值」和「按作用域创建的资源」，factory 与
  singleton 不需要第二套 DI。
- 负面：effect 观察到的是传递失效而不是派生值相等，写入未改变派生值的上游会多跑一次 effect；
  文档要求 effect 内自行判断，或在 `computed` 上做值级守卫。
- 负面：父、兄弟、后代 scope 之间的依赖被拒绝；需要聚合子作用域数据时，由子 effect 写回父 scope
  的状态，而不是让父 effect `watch` 子节点。
- 正面（验证场景修订）：per-player 购物车可以直接 `ref.watch(rootPrice())` 计算总价。早期草案曾
  拒绝一切跨 scope 依赖，限时商店场景证明那会迫使每个玩家作用域手工镜像全局价格；改为「子可依赖
  祖先」后，派生写法与同一 scope 内完全一致，且关闭子 scope 时边会自然断开。
- 负面：`SignalScope` 是公共类型且根 scope 可被误关闭；文档明确根 scope 归 `Zero` 所有，子 scope
  才由调用方关闭。
- 中性：公共类型预算 83→90，仍低于 100；不改变模块图、端口清单、发布坐标与依赖。

## 替代方案

- **新增 `signal` 切片与模块。** 会让「八切片、十模块」不变量失效，需要同步改 `PROJECT.md`、
  `Slices`、`owners.md`、规则目录与发布矩阵；本能力仍属 runtime 的职责范围，收益不足。
- **用 `ThreadLocal` 做隐式追踪以贴近 Riverpod。** 被 `SourceRulesTest` 明确禁止；实例求值栈在
  单线程图内等价，且不引入类加载器泄漏和跨实例污染。
- **在 kernel 实现全部引擎，异步也放 kernel。** kernel 不能引用 `api.runtime.Scheduler`；为此新增
  调度端口会破坏「八个端口」不变量，而 async 只占 API 很小一部分。
- **允许任意线程写、内部加锁并把 effect 调度回主线程。** 复杂度高、跨线程可见性语义难以测试；
  与 Selection API 的 GLOBAL 契约不一致。
- **完整照搬 Riverpod（provider override、family、autoDispose）。** 会显著扩大公共面与语义边界；
  `fork()` + `Ref.onDispose` + `computed` 已覆盖当前需求，其余留待有真实用例的新 ADR。
- **给信号图加子容器/Bean 查找。** 会制造第二个对象身份图，违背「容器管对象」的边界。

## 复核日期

2027-06-30（与下一次公共面盘点、v1.1 数据/命令运行时评估同步；届时复核 effect 的值级抑制、
`AsyncSignal` 是否需要取消语义与 `SignalScope` 的命名诊断）。
