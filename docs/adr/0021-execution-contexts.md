# ADR-0021: Unified execution contexts for Paper and Folia

> English summary: `0.9.0` adds `ExecutionService`, `Executor` and `Execution` in the `runtime`
> slice behind `Zero#executors()` and `Platform#execution()`; global, asynchronous, region and
> entity contexts are explicit, result chains return to the owning context, and no API hides
> Folia's concurrency boundaries or adds a main-thread alias.

- 状态：accepted
- 日期：2026-12-14
- 决策者：runtime owner / architecture owner
- 关联：`docs/ultikits-zero-design.md` §3.5、§3.7、§5.3、§6.4；ADR-0014；ADR-0017；ADR-0020；`ARCH-Z03`、`ARCH-Z05`、`ARCH-Z07`、`ARCH-Z15`

## 背景

现有 `Scheduler` 只表达两个上下文：`sync`/`runLater`/`runRepeating` 走 GLOBAL，
`runAsync`/`runAsyncRepeating` 走 ASYNC。ADR-0017 在交付选择 API 时明确把 REGION/ENTITY 亲和列为
非目标，`COMPATIBILITY.md` §9 也写着「Entity or chunk affinity in Zero's `Scheduler`」不做。结果是：

1. 插件作者要在业务代码里判断当前是 Paper 还是 Folia，再决定用 `BukkitScheduler`、
   `GlobalRegionScheduler`、`RegionScheduler` 还是 `EntityScheduler`；
2. `zero.selection()` 的 handle 明确要求 global 线程，Folia 区域事件里的玩家操作没有安全的 Zero
   入口，只能直接调用服务器 API；
3. 异步加载完成后回到「对应玩家的上下文」需要手写两段调度，且很容易捕获已经失效的玩家或跨 region
   访问状态；
4. UltiTools 生态的日常工作流已经包含「取附近玩家、异步读数据、回到玩家线程写回」这类链路，缺少统一
   抽象会把 Folia 支持变成大量重复判断。

同时，本仓库的约束决定了实现方式：

- `Scheduler` 是稳定的小接口，直接塞入 region/entity/异步结果会同时扩大它的职责和破坏面；
- `ThreadLocal` 被 `SourceRulesTest` 禁止，静态注册表被 `ARCH-Z06` 禁止，不能做隐式上下文传播；
- 8 个切片、10 个模块、公共类型预算 100 是既有不变量；ADR-0020 已经把端口数从 8 提到 9；
- 内核 `RuntimeBackend` 不能引用 Bukkit 类型，而 region/entity 调度需要世界、区块或实体；
- 「不要试图让所有代码都看起来像在同一个线程中运行」是本次变更的硬性原则，不能提供会掩盖并发边界的
  便捷 API。

## 决策

1. **归属 `runtime` 切片，不新增切片、模块或发布坐标。** 新增契约包
   `com.ultikits.zero.api.runtime.execution`，公共顶层类型恰好 3 个：`ExecutionService`、
   `Executor`、`Execution`。内部实现 `ExecutionImpl` 放在同切片 `.internal`。公共类型预算从
   ADR-0020 交付后的 92 增至 **95/100**。
2. **一个 `Executor` 类型，四种上下文实例。** `ExecutionService` 提供 `global()`、`async()`、
   `region(Location)`、`region(World, int, int)` 和 `entity(Entity)`；不为每种上下文再造
   `GlobalRegionExecutor`/`RegionExecutor`/`EntityExecutor`/`AsyncExecutor` 四个顶层接口。
   上下文通过工厂方法表达，调用点仍然统一。
3. **不提供 `main()`，也不提供阻塞 `join()/get()`。** Paper 上 `global()` 就是主线程；Folia 没有
   主线程，`main()` 会让调用点误以为主线程拥有任意 region 状态。`Execution` 只提供回调链；
   `join()` 在 global 线程上可能死锁。需要等待结果的代码应显式 `thenOn(...)` 到目标上下文。
4. **`execute` 永远排队，不内联。** 即使 `isCurrent()` 返回 true，动作也排到目标上下文的下一个执行
   点。`isCurrent()` 只是「当前线程是否拥有该上下文」的信息查询，不是「可以就地执行」的许可。
   这保留了事件、命令和下一 tick 的边界。
5. **`Execution` 是独立的小接口，不暴露 `CompletableFuture`。** `then` 在产出上下文运行；
   `thenOn(Executor|Entity|Handle)` 在目标上下文运行；`onError` 在产出上下文运行。每次注册是独立
   回调，不是串行 stage。供应商失败或返回 null 都会使执行失败；失败以 `ZERO-5006`（或原
   `ZeroException` 的错误码）记录，`onError` 是反应钩子而不是消音器。取消是 best-effort，已启动的
   供应商不会被中断。
6. **平台映射：Paper 与 Folia 共用一份 Bukkit 实现。** 新增
   `bukkit.runtime.execution.internal.BukkitExecutionService`：`global()`/`async()` 继续走
   `RuntimeBackend.schedule`；`region()`/`entity()` 使用 Paper API 中的 `RegionScheduler` 与
   `EntityScheduler`。Paper 26.3 已把这套 Folia 调度器 shim 到主线程，Folia 上是真实 region 调度，
   因此不需要新的运行时探测，也不需要给 `RuntimeBackend` 增加 region/entity 方法。端口数保持
   ADR-0020 之后的 9。
7. **不隐藏并发边界。** `global()` 只拥有 global region/主线程状态；`region(location)` 只拥有
   该 chunk 的 region，不跟随实体移动；`entity(entity)` 跟随实体传送但在移除后 retired；`async()`
   不得触碰实时服务器状态。`thenOn(entity)` 只把回调送回该实体所属 region，不使跨 region、仓库、
   配置或信号写入变得安全。
8. **Handle 仍是 global-thread 抽象，新增 `Handle#execute`。** `PlayerHandle`/`EntityHandle` 解析
   目标需要读服务器状态，因此和现有 handle 操作一样要求 GLOBAL，违反抛 `ZERO-5005`。Folia 区域
   事件里应使用 `zero.executors().entity(player)`（已持有实时 `Player`），而不是 handle。
   `Execution.thenOn(Handle)` 在 global 线程解析后转投实体上下文，缺席目标静默跳过；文档推荐优先
   传实时 `Entity` 以避免额外 global hop。
9. **错误与生命周期。** 新增 `ZERO-5006`（execution scheduling or callback failed），覆盖 region
   世界未加载、回调异常等；关闭后提交复用 `ZERO-5002`；参数错误使用标准 NPE/IAE。执行服务由
   `Zero` 拥有，`Zero.close()` 取消其任务；接口不暴露 `close()`。
10. **入口与测试。** 新增 `Zero#executors()`、`Platform#execution()`，并把 `ExecutionService`
    注册为可注入服务。api 层用无服务器 `ExecutionImplTest` 固定回调上下文；bukkit 层用
    MockBukkit `BukkitExecutionServiceTest` 固定 global/async/region/entity、retired、世界卸载、
    close 与回调失败；Paper/Folia 平台测试固定 `execution()` 装配；ProgressiveAdoptionTest 固定
    首次使用创建与复用。
11. **版本与文档。** 变更按 `0.9.0` 的 Unreleased 列车落地：POM 仍为已发布的 `0.8.0`，公共 API
    标 `@since 0.9.0`、包状态 experimental。ADR、`COMPATIBILITY.md` §2.9、API 参考、线程指南、
    Folia 指南、选择指南、cookbook、迁移表、停用台账、当前树、规则清单与生成式 API 索引同步更新。

## 后果

- 正面：业务代码可以用同一套调用表达 global、async、region 和 entity 四种意图，Paper/Folia 的
  差异收敛在平台层，不再散落在每个功能里。
- 正面：`thenOn(player, ...)` 让「异步读取 → 回到玩家上下文」成为一条可读链路；不可用时跳过而不是
  抛出跨线程异常。
- 正面：上下文是显式的。`region`/`entity` 的调度器只在真正的拥有者线程执行；`isCurrent` 和
  文档反复强调它们不等于 global 安全。
- 正面：没有新增端口、模块、线程或第三方依赖；`RuntimeBackend` 与 `Scheduler` 行为不变；Paper 与
  Folia 共用同一份执行服务。
- 负面：`Platform` 再增加一个必需方法 `execution()`，自定义 `Platform` 实现必须补上；ADR-0020
  已经记录了同一类源不兼容。写入 `docs/deprecation.md` 的 0.9.0 段。
- 负面：`EntityExecutor` 持有实体引用；文档要求不要长期保留 executor。移除后的 retired 语义由
  平台调度器负责。
- 负面：`thenOn(Handle)` 需要一次 global hop；这是因为 handle 解析必须落在 global 线程。
  对性能敏感的路径应使用实时 `Entity`。
- 负面：不提供重复 region/entity 任务和阻塞等待；这些是明确的非目标，避免在 0.9.0 扩出第二套
  调度语义。
- 中性：公共类型预算 92→95，仍低于 100；不改变模块图、切片、发布坐标或端口数。

## 替代方案

- **为四种上下文各建一个顶层类型。** 公共面增加 4 个以上类型，工厂和文档重复；调用点仍然需要知道
  具体类型。一个 `Executor` 加工厂方法已经能表达意图。
- **把 region/entity 方法塞进 `Scheduler`。** 会让稳定的小接口同时承担 tick、上下文和结果链职责，
  并迫使所有现有实现重写；`Scheduler` 保持 global/async。
- **新增 `ExecutionBackend` 端口。** 需要第 10 个端口，且 `RuntimeBackend` 已经承载 global/async；
  Paper 的 shim 让 region/entity 不需要新的抽象层。
- **返回 `CompletableFuture`/`CompletionStage`。** 回调会在完成线程上运行，调用方无法从类型上看出
  上下文；这正是要避免的「看起来像同一个线程」。
- **提供 `main()` 别名。** Folia 没有主线程；别名会让 region 状态在主线程上被误用。
- **提供 `join()/get()`。** 阻塞 global 线程可能死锁，也会鼓励把异步链路写回同步。
- **`execute` 检测到 `isCurrent()` 时内联。** 会改变下一 tick 语义，并让事件/命令边界变得不可预测。
- **让 region/entity 方法也要求 global 线程。** 等于放弃 Folia 的区域并行能力。
- **用 `ThreadLocal` 传递当前上下文。** 被 `SourceRulesTest` 禁止，且多实例/类加载器下不可靠。

## 复核日期

2027-06-30（与下一次 Folia/Paper 基线升级、公共面盘点和 region/entity 重复任务需求同步）。