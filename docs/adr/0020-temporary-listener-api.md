# ADR-0020: Port the UltiTools temporary listener as `ZeroListener`

> English summary: `0.9.0` adds `Zero#listener(Class)`, a non-generic `ZeroListener` handle with a
> typed builder in the `runtime` slice, a new `ListenerRegistrar` platform port and two controlled
> platform types (`Event`, `EventPriority`); the runtime owns every temporary listener, registration
> is global-thread only, and `Zero.close()` removes what is still registered.

- 状态：accepted
- 日期：2026-12-14
- 决策者：architecture owner / runtime owner
- 关联：`docs/ultikits-zero-design.md` §3.7、§3.8、§5.10；ADR-0003；ADR-0012；ADR-0014；ADR-0019；`ARCH-Z05`、`ARCH-Z07`、`ARCH-Z09`、`ARCH-Z14`、`ARCH-Z15`

## 背景

UltiTools 提供 `TempListener`：`TempListener.common(EventClass).filter(...).eventHandler(...)` 构建一个
只处理单次事件的监听器，handler 返回 `true` 时自动注销。这个能力在真实插件里对应「选择下一次右键的
方块」「等待玩家输入一行聊天」「限时确认」等一次性交互；用组件监听器实现需要额外的状态字段和手写注销。

Zero 目前只覆盖组件路径：实现 `org.bukkit.event.Listener` 的组件在激活阶段由
`ZeroRuntime#registerListeners` 交给 `RuntimeBackend#registerListener(Object)`，随后随关闭注销。
种子设计 §5.10 也把事件范围限定为「实现 `Listener` 的组件自动注册；不引入自定义事件注解」。因此：

1. 组件监听器要求监听器与插件同寿，无法表达「只处理下一次事件」；
2. `RuntimeBackend` 位于 `kernel`，`ARCH-Z01` 禁止它引用任何 Bukkit 类型，无法承载按事件类的动态注册；
3. UltiTools 的实现依赖 `SimpleTempListener.REGISTERED` 静态注册表，与 `PROJECT.md` 规则 5 和
   `ARCH-Z06`（无静态可变状态）冲突，且没有 `Zero.close()` 清理，插件重载时会残留注册；
4. 种子设计同时承诺「监听器异常由平台记录，不传播到其他监听器」「任务不得跨 `close()` 存活；
   关闭后新任务抛 `ZERO-5002`」，动态监听器必须满足同样的语义；
5. 受控平台类型清单（§3.7、ADR-0003）是封闭的，新增签名类型必须走 ADR 并写入 API 索引。

## 决策

1. **归属 `runtime` 切片，不新增切片、模块或发布坐标。** 新增契约包 `api.runtime.listener` 与端口包
   `api.runtime.spi`；公共顶层类型恰好两个：`ZeroListener`（非泛型句柄，含嵌套 `Builder` 与
   `EventHandler`）和 `ListenerRegistrar`（平台端口）。本决策新增两个顶层类型，与同批的 ADR-0021
   合计后公共类型预算为 **95/100**；嵌套类型不计数。
2. **入口与形态对齐 UltiTools 的调用习惯，但由实例拥有。** `Zero#listener(Class<E extends Event>)`
   返回 `ZeroListener.Builder<E>`；`build()` 产出一个未注册的句柄，`register()` 安装，`listen(handler)`
   是「构建并注册」的便捷写法。`ZeroListener` 本身不带类型参数：句柄只负责生命周期，事件类型由
   builder 承载。这正是请求中的写法 `ZeroListener listener = zero.listener(...)....build()`。
3. **分发语义。** 每个匹配事件依次经过事件类检查、`filter`、`handler`：filter 返回 `false` 时跳过
   handler 且保持注册；handler 返回 `true` 时在处理完成后立即注销；`priority` 与 `ignoreCancelled`
   直接映射到服务器的注册语义，被 `ignoreCancelled` 跳过的事件不消耗一次性监听；`expiresAfter(Ticks)`
   从 `register()` 起算，到期自动注销，`unregister()` 取消计时。filter 或 handler 抛出的
   `RuntimeException` 记录 warning 后忽略，监听器保持注册——与种子设计 §5.10 以及 `TaskScheduler`、
   `BukkitUiBackend` 的既有处理一致，不新增错误码。
4. **生命周期由实例拥有，不用静态注册表。** 组合根为每个 `Zero` 惰性创建一个
   `api.runtime.listener.internal.TemporaryListeners` 注册表，并在首次创建时向
   `RegistrationLedger` 登记一条聚合清理项；`Zero.close()` 注销仍处于注册状态的临时监听。注销是幂等的，
   已注销的句柄可以再次注册。关闭后构建或注册抛 `ZERO-5002`。**`register()` 必须是 GLOBAL**，否则抛
   `ZERO-5001`；`unregister()`、`isRegistered()` 与构建可在任意线程，handler 运行在事件自身线程。
5. **新增第九个端口 `ListenerRegistrar`。** 端口签名只包含 `Class<? extends Event>`、`EventPriority`、
   `ignoreCancelled` 与 `Consumer<Event>`，返回可注销的 `Registration`；不暴露服务器的 `Listener` 类型。
   内置实现 `bukkit.runtime.internal.BukkitListenerRegistrar` 每次注册创建一个独立的 marker listener，
   因此注销只影响本次注册；Paper 与 Folia 共用它（事件注册不是区域调度）。`Platform#listenerRegistrar()`
   是新的工厂方法，内置平台与测试夹具同步实现。
6. **按 ADR-0003 的追加程序新增两个受控平台类型**：`org.bukkit.event.Event`（泛型上界与 handler 参数）
   与 `org.bukkit.event.EventPriority`（builder 与端口参数）。同步更新 API 索引的 `platformTypes`、
   签名扫描白名单与 `docs/architecture/rules.md` 的 `ARCH-Z09` 备注。`org.bukkit.event.Listener`
   不进入公开签名：端口用 `Registration` 句柄替代。
7. **复用既有错误码，不扩 5xxx 段。** `ZERO-5001` 覆盖非全局线程注册，`ZERO-5002` 覆盖关闭后使用；
   `filter`/`handler` 异常只记日志（错误目录现有语义不变）。
8. **版本与文档。** 变更按 `0.9.0` 落地（当前 POM 仍为已发布的 `0.8.0`，条目进入 Unreleased），
   公共 API 标 `@since 0.9.0`、包状态 experimental；ADR、`COMPATIBILITY.md` §2.8、API 参考、指南、
   cookbook、迁移表、停用台账、缺口审计、当前树、规则清单、owners 与生成式 API 索引同步更新。

## 后果

- 正面：一次性交互不再需要手写「注册 → 判断 → 注销」样板，也不需要为每种事件建一个组件类；
  注册、自注销、超时和关闭清理收敛到一处，插件重载不会残留监听。
- 正面：状态机放在 `api.runtime.listener.internal`，用 fake 端口即可做无服务器单测；平台层只保留
  `ListenerRegistrar` 的薄实现，Folia 与 Paper 复用同一注册路径。
- 正面：静态注册表被实例级注册表取代，符合 `ARCH-Z06` 与「每个插件拥有自己的 `Zero` 实例」的既有约束；
  ledger 让 `ARCH-Z14` 继续成立。
- 负面：`Platform` 新增必需方法，自定义 `Platform` 实现必须补 `listenerRegistrar()`，否则源不兼容。
  该变更写入 `docs/deprecation.md` 的 `0.9.0` 段，并给出返回 `BukkitListenerRegistrar` 的样板。
- 负面：端口数从 8 变为 9，`current-tree.md` 的端口清单与「新端口需要 ADR」的复核项随之更新。
- 负面：受控平台类型从 14 项变为 16 项；两个类型都是事件体系的值/枚举，不涉及机制句柄，风险可控。
- 中性：本决策新增两个顶层类型，同批 ADR-0021 再增三个，公共类型预算为 95/100，仍低于 100；
  不改变模块图、切片、依赖与发布坐标。

## 替代方案

- **沿用 `TempListener.common(...)` 的静态入口与静态 `REGISTERED` 集合。** 直接违反 `ARCH-Z06` 与
  `PROJECT.md` 规则 5；静态集合还会跨 `Zero` 实例串味，无法在重载时确定性清理。
- **把全部实现放进 `bukkit` 模块，由 `Platform#listeners()` 返回注册表。** 语义（过滤、自注销、超时、
  线程检查）会落在平台层，`api` 只能得到空接口，单元测试必须依赖 MockBukkit；且 Folia 需要再委托一层。
  本决策把语义留在 `api.runtime.listener.internal`，平台只提供注册端口。
- **扩展 `RuntimeBackend` 承载按事件注册。** `kernel` 不能引用 `org.bukkit`（`ARCH-Z01`）；用 `Object`
  参数会丢掉类型并让自定义平台难以实现。
- **把 `Platform#listenerRegistrar()` 设为 `default` 并抛 `UnsupportedOperationException`。** 自定义平台会
  在调用 `zero.listener(...)` 时才失败，错误更晚、更难定位；内置平台的必需方法比运行时兜底更清晰。
- **在 `ZeroListener` 上保留泛型。** 请求的写法与 UltiTools 一致使用非泛型句柄；类型信息在 builder 上，
  句柄只承担注册/注销/查询，较少类型参数也降低使用成本。

## 复核日期

2027-06-30（与下一个 minor 的公共 API 复核同步；若 Paper 事件注册模型变更，或端口数继续增长，重新评估）。
