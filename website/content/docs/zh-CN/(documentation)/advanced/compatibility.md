---
title: "兼容性策略"
description: "核对平台版本与接入方式，了解 API 契约、重载行为、数据容量和升级要求。"
---

本策略适用于 1.0 之前的版本，以 `0.9.0`（渐进式接入）为基线，由发布负责人在每次发布时复核。

选择服务端和发行包、规划升级，或判断哪些操作可以在运行中的服务端执行时，请查阅本页。安装步骤见[快速开始](/docs/getting-started/installation)，故障恢复步骤见[错误代码目录](/docs/development/error-codes)。

[平台](#1-platform-baseline) · [API 行为](#2-status-of-the-public-api) · [临时监听器](#28-temporary-listeners) · [执行上下文](#29-execution-contexts) · [部署](#3-access-modes) · [重载](#5-reload-semantics) · [持久化](#6-persistence-and-capacity-json-backend-v1) · [升级](#7-versioning-and-deprecation) · [消息键](#8-framework-message-keys)

## 1. 平台基线 [#1-platform-baseline]

| 项目 | 支持范围 | 验证方式 |
| --- | --- | --- |
| 服务端 | Paper `26.3.build.258-stable`，以及提供相同 Paper API（包括 `io.papermc.paper.threadedregions.scheduler`）的 Folia 构建 | 构建依赖、MockBukkit 激活测试和 Folia 运行时测试 |
| Java | 25 | Enforcer `[25,26)` |
| 文本 | Adventure `5.2.0`，由 Paper 或 Folia 提供 | 依赖策略 |
| Minecraft API 版本 | `1.21`，由接入 Zero 的插件声明 | 示例 `plugin.yml` |
| 发行包 | `UltiKits-Zero-Paper`（Paper 和 Folia，运行时选择后端） | `PublishArtifactIT`、`RelocationIT` |

服务端兼容性承诺仅覆盖上述 Paper API 基线。插件描述文件中的 `api-version` 字段本身无法证明与更早版本的服务端兼容。扩展支持范围需要单独决策，并提供相应的测试矩阵。

Folia 使用相同的 API 和不同的运行时后端。`Scheduler.sync` 将任务提交给全局区域调度器，`runAsync*` 使用异步调度器。`zero.executors()` 在此基础上提供显式的区域和实体上下文；实体和区域的线程归属规则仍然有效，使用 executor 也不会让跨区域或全局状态变得安全。声明 `folia-supported: true` 前，请先阅读 [Folia 与区域调度](/docs/advanced/folia-and-regions)。CI 中的真实服务端测试依赖预先配置的下载地址。仅凭构建通过，无法确认某个特定的服务端程序已实际运行过测试。

## 2. 公共 API 的状态 [#2-status-of-the-public-api]

[API 索引](https://github.com/UltiKits/Zero/blob/main/compatibility/api-index.json)记录了各公共类型的状态。`0.9.0` 的公共 API 仍处于**实验阶段**。`Zero` 和 `ZeroBuilder` 的渐进式接入方法复用现有类型。`ApiIndexTest` 将顶层类型数量限制在 100 个以内，详见 [ADR-0010](/docs/development/adrs/0010-api-budget-and-v02-surface)。以 `.internal` 结尾的包没有兼容性保证。

各版本的具体变化见[更新日志](/docs/development/changelog)和[迁移记录](/docs/development/deprecation)。当前方法签名见 [API 参考](/docs/api-reference)。

### 2.1 命令声明与错误 [#21-command-declarations-and-errors]

- 默认情况下，类型为 `CommandSender` 或其子类型的参数表示发送者。`Player` 将路由限制为玩家使用，`ConsoleCommandSender` 限制为控制台使用，`CommandSender` 两者均可。其他子类型通过 `isInstance` 检查。
- 用 `@Sender` 显式声明发送者，用 `@Arg("player") Player target` 绑定玩家参数。避免在同一个参数上同时使用两个注解。
- 自动生成的帮助与 Tab 补全会根据权限、OP 身份和发送者类型隐藏不可用的路由。显式声明的 `help` 路由优先于自动生成的帮助。
- 同步和异步命令的方法体抛出异常时，框架都会记录 `ZERO-1106` 并向发送者返回 `command.error`。参数绑定失败、权限不足和发送者不匹配不会记为执行失败。
- 注册参数解析器和补全建议键时，`ZeroBuilder` 会拒绝重复注册。
- 同一路由仍在执行时，`@UsageLimit(UsageLimit.Scope.SENDER)` 拒绝来自同一发送者的再次调用，`@UsageLimit(UsageLimit.Scope.ALL)` 拒绝来自所有发送者的再次调用，包括控制台。发送者立即收到 `command.busy`，本次调用视为已处理。路由返回、抛出异常或完成异步任务时，Zero 会释放锁。因忙碌被拒绝的调用不消耗冷却时间。
- `@Cooldown` 可以指定以秒为单位的固定 `value`，也可使用通过 `ZeroBuilder.cooldown(String, IntSupplier)` 注册的 `key`。每次检查冷却时都会重新读取该键，因此配置中的值在重载后即可生效。解析结果小于或等于零时，本次调用没有冷却限制。提供器抛出异常时，框架会报告 `ZERO-1106` 并拒绝调用。

### 2.2 配置与文本 [#22-configuration-and-text]

- 所有字段的转换或约束错误都会汇总到同一个 `ZeroException`，以 `file:path` 标明位置。只要有一个字段校验失败，模型字段就不会改变，缺失的键也不会写入文件。
- `@Range` 按 `double` 比较小数字段，拒绝非有限数值。
- `@Entry` 支持 `List<T>` 和 `Set<T>`，其中的元素支持与普通标量字段相同的类型。
- `Text.of(key, args...)` 和 `Text.parsed(template, args...)` 会将具名参数保存在文本值中。`Messages.render` 会将这些参数与调用时传入的参数合并，重名时优先使用调用时传入的值。使用相同标记调用 `Items.render` 和 `Items.read` 时，参数可随物品快照一同保存和恢复。独立的物品堆编解码器见[第 6 节](#6-persistence-and-capacity-json-backend-v1)。
- 已注册的 `ConfigConverter` 优先于对应类型的内置转换规则，也适用于 `List<T>` 和 `Set<T>` 的元素。`read` 返回 null 时校验失败。
- `ConfigModel.save()` 先校验全部配置项，任何一项失败都不会写入。校验成功后，原位替换已有值并保留缩进和行内注释，按声明的注释追加缺失键，保留未知键，最后通过临时文件替换原文件。文件系统支持时，写入器会请求原子移动。如果目标路径当前是 YAML 分节，保存会被拒绝并报告 `ZERO-2101`。写入失败报告 `ZERO-2103`。
- 内置配置类型还包括 `Material`、`NamespacedKey` 和按名称查找的 `World`。
- 首次绑定完成、文件中的值已写入模型后，`ConfigModel.onBound()` 会执行一次。启动时声明的模型在常规组件初始化前绑定。按需创建的模型在首次访问时绑定。钩子抛出异常会使本次绑定失败。之后每次成功重载时使用 `onReload()`。失败处理详见[重载语义](#5-reload-semantics)。
- `Messages.sendTitle` 会按每位接收者的语言分别渲染标题和副标题。默认渐入 0.5 秒、停留 3 秒、渐出 1 秒。显式传入的时长不能为负数。空副标题可传入 `Text.plain("")`。
- `Messages.has(MessageKey)` 和 `has(String)` 用于检查已加载的任意语言目录中是否存在该路径。渲染缺失的键时会显示键本身，不会抛出异常。
- 除 `MessageKey` 和 `Text` 外，`Messages.send`、`render` 和 `sendActionBar` 也接受消息目录的路径字符串。路径在当前插件的命名空间内解析。

### 2.3 数据与界面 [#23-data-and-ui]

- 在 `zero.dataStore().transaction(...)` 内首次打开的表会加入该事务的快照，随事务一同提交或回滚。
- `Repository.findFirst(query)` 返回排序后查询窗口内的第一条结果。`exists(query)` 忽略窗口，以全部匹配行的 `count(query) > 0` 判断是否存在。
- `DataStore.transactionReturning(Function)` 在提交后返回回调结果。`transaction(Consumer)` 接受无返回值的回调。两种方式都会在回调抛出异常时恢复内存快照。提交失败的处理见[写入与恢复](#writes-and-recovery)。
- `Query.limit(int)` 和 `Query.offset(int)` 在筛选、排序之后限定结果窗口。`query` 返回窗口内的结果，`page` 在窗口内分页，`count` 忽略窗口，`deleteAll(Query)` 仅删除窗口内的行。`Op.LIKE` 支持 `%` 和 `_`，匹配字符串列时忽略大小写。它没有转义字符，非字符串值始终不匹配。
- 玩家关闭菜单、调用 `UiService.close` 或玩家退出时，`Menu.Builder.onClose(...)` 会在会话结束时执行一次。`UiService.update` 原位刷新、更新时退回到重新打开菜单的流程，以及插件关闭都不会调用它。`Button.of(...)` 的操作在背包关闭后执行，因此关闭回调可能先于按钮操作运行。
- 菜单大小相同时，`UiService.update` 会替换当前菜单并重新绘制各槽位。需要同时更改显示标题时，应打开新背包。
- `Button.refresh(...)` 在执行操作时保持菜单打开，适合调用 `UiService.update`。`Button.of(...)` 仍先关闭菜单。`Menu.Builder.fill(...)` 创建的填充按钮采用刷新模式，点击后保持打开且不执行操作。
- `PagedMenu` 会为导航保留最后一行。页码会被限制在有效范围内。空菜单也有一页，单页菜单不显示导航。导航使用刷新按钮，直接原位重绘，无需关闭后再打开。
- `UiService.isOpen(Player)` 和 `UiService.current(Player)` 用于查询会话。返回的 `Menu` 是上次打开或更新时保存的不可变值。
- 玩家按下对话框的取消按钮时会调用 `Form.Builder.onCancel(...)`。必填字段为空时会重新打开表单，不会调用取消回调。
- `Form.TextField.initial` 用于预填对话框的输入框。即使提供了初始值，玩家清空可选字段后仍会提交空白回答。三参数构造器会创建初始值为空的字段。
- `Menu.Builder.button(row, column, ...)` 按从零开始的行列坐标放置按钮。行号超出 `0..rows-1` 或列号超出 `0..8` 会被拒绝。`Menu.Builder.fillBorder(...)` 只在外围一圈（首行、末行、首列、末列）放置无操作的刷新按钮。显式按钮始终优先。同时使用 `fill` 和 `fillBorder` 时，外圈优先使用边框填充。

### 2.4 运行时 [#24-runtime]

- 在 `@Component` 或 `@Service` 的字段上标注 `@PlayerCache`，可在玩家退出时移除相关条目。字段必须已初始化，类型为 `Map<UUID, ?>`、`Set<UUID>` 或 `Map<?, UUID>`，不能是静态字段，也不能同时标注 `@Autowired`。其他形式会导致激活失败，错误码为 `ZERO-4104`。条目仅保存在内存中，不提供持久化或恢复保证。激活后不得替换集合引用。如果被移除的映射值（`Map<UUID, ?>`）或映射键（`Map<?, UUID>`）实现了 `AutoCloseable`，移除后会调用其关闭方法。关闭失败会记录 `ZERO-4105`，其余条目仍会继续处理。`SignalScope` 实现了 `AutoCloseable`，因此使用 `Map<UUID, SignalScope>` 或保存 `AutoCloseable` 会话对象的映射，可在每位玩家离开时释放对应的作用域。
- 缓存清理在玩家退出事件的处理线程上执行。在 Folia 上，如果事件在区域线程触发，而关闭回调需要全局线程，就必须显式调度。
- `@Scheduled` 接受正整数 `period` 或一个 `periodKey`。固定延迟不能为负数。正数 `delay` 和 `delayKey` 不能同时设置。使用 `ZeroBuilder.scheduleTicks(String, ToIntFunction<Zero>)` 注册键的解析逻辑。未知键或解析后周期不为正数会导致激活失败，错误码为 `ZERO-4103`。提供器抛出异常也可能导致激活中止。提供器返回负延迟时按零处理。使用 `async = true` 可让任务在工作线程执行。
- 时间参数的变更和失败处理见[重载语义](#5-reload-semantics)。服务访问和异步回调见[线程指南](/docs/core-concepts/runtime-and-threading)。

### 2.5 选择查询 [#25-selection]

- `zero.selection()` 返回用于查询玩家、实体和区块的 `SelectionService`。批量查询产生实时选择集。每次调用终端操作（`toList`、`count`、`exists`、`forEach`、`first`、`snapshot`）都会重新执行查询，因此玩家加入、离开或权限变化会反映在下一次求值中。
- `snapshot()` 固定当前成员，`first()` 固定零个或一个引用。任何线程都可以读取已捕获的成员关系，但玩家、实体或区块本身仍是实时对象。实时查询求值、解析 UUID 句柄和读写其属性都要求全局线程，否则会报告 `ZERO-5005`。仅获取访问器或读取 UUID 不会触发对象解析。
- 在线玩家和按权限筛选的玩家先按名称排序（忽略大小写），再按 UUID 排序。附近的对象按距离平方排序，距离相同时按 UUID 排序。`entitiesOfType` 和 `entitiesInWorld` 按 UUID 排序。`loadedChunksNear` 先按区块距离平方排序，再按 X、Z 坐标排序。
- 查询只包含在线玩家和已加载的区块，查询本身不会加载区块。`entitiesNear` 的结果包含玩家。句柄指向的对象不存在时，`isPresent()` 返回 false，`ifPresent` 跳过操作，读取属性和直接执行操作则抛出 `NoSuchElementException`。
- 必填参数为 null 时会抛出指明参数名的 `NullPointerException`。`limit` 为负数、半径为负数或非有限数值、权限节点为空白字符串时都会抛出 `IllegalArgumentException`。
- Folia 上的实时选择查询要求全局线程，同时还须遵守服务端对区域和实体归属的要求。
- `PlayerHandle#execute` 和 `EntityHandle#execute` 在全局线程解析目标，再把动作排队到所属上下文。非全局线程调用会抛 `ZERO-5005`，目标不存在会抛 `NoSuchElementException`。Folia 区域回调中已经持有实时 `Player` 或 `Entity` 时，请改用 `zero.executors().entity(entity)`。

### 2.6 响应式状态 [#26-signals]

- `zero.signals()` 返回根 `SignalScope`，也可以通过构造器注入。根作用域由 `Zero` 实例持有，在 `close()` 时释放。调用 `fork()` 的代码负责管理子作用域。关闭作用域时先释放子作用域，再按创建顺序的逆序释放节点并执行关闭回调。清理失败会被收集并以 `ZERO-4207` 记录。
- `Signal` 表示可写状态，`ReadOnlySignal` 提供只读视图。`scope.computed(...)` 在首次读取和失效后的下一次读取时计算。`scope.effect(...)` 立即运行。之后发生失效时，它会在最外层写入或 `batch(...)` 结束后同步执行。即使派生值与原值相等，副作用也可能再次执行。只应在状态切换时触发的操作需要自行判断状态是否变化。循环更新无法稳定时会报告 `ZERO-4206`。
- 写入、读取计算值、执行副作用和修改作用域都需要全局线程（`ZERO-4202`）。状态信号允许在任意线程读取快照。值按引用共享，应发布不可变值。若 `Objects.equals` 或自定义判定函数认为新旧值相等，依赖该信号的节点将保持不变。禁止写入 null。
- 求值时，`Ref.watch` 和 `get()` 会跟踪依赖，`peek()` 只读取而不建立依赖。`Ref.onDispose` 注册的清理操作会在重新求值前和释放时执行。超出本次求值范围使用 `Ref` 会报告 `ZERO-4204`。节点只能依赖自身作用域或祖先作用域中的信号。依赖兄弟、后代、节点自身或其他图的信号会被拒绝，错误码为 `ZERO-4201`。计算值的求值过程不得写入信号（`ZERO-4204`）。
- `scope.async(scheduler, loader)` 先发布 `AsyncValue.Loading`，然后发布 `Data` 或 `Error`。加载器异步运行，应避免访问实时服务端状态。结果在全局线程投递。`refresh()` 在加载期间保留前一次的值，并丢弃被新请求取代的结果。关闭作用域后停止投递。加载错误可通过异步状态查看。
- 访问已释放节点会报告 `ZERO-4203`。在求值、批处理或分发副作用期间关闭作用域会报告 `ZERO-4204`。求值期间创建节点或释放订阅也会报告 `ZERO-4204`。

### 2.7 渐进式启用 [#27-progressive-activation]

- `ZeroPlugin` 的子类只需继承基类：`platform()` 默认返回 `PaperPlatform.create(this)`，在 Folia 服务器上选择 Folia 后端。重写此方法可提供自定义 `Platform`。`configure(...)` 可选。即使 `onZeroEnabled` 或 `onZeroDisabled` 抛出异常，Zero 仍会关闭实例。
- 普通 `JavaPlugin` 调用 `Zero.builder(this, PaperPlatform.create(this))` 并负责 `close()`，或实现 `PlatformFactory` 以使用单参数构建器。两种关闭方式见[生命周期指南](/docs/core-concepts/lifecycle)。
- `ZeroBuilder.scan(...)` 是可选的。不扫描包也不显式声明任何类时，仍可以调用 `enable()` 创建实例，各服务在首次使用时启动。`ZeroPlugin` 仍默认扫描主类所在的包。
- `ZeroBuilder.command(Class)`、`component(Class)` 和 `config(Class)` 每次声明一个类。显式声明的类与扫描发现的类遵循相同的校验、构造、注入和关闭流程。两种来源按类名合并，重复发现的类只安装一次。声明缺少对应注解的类会立即抛出 `IllegalArgumentException`。声明结构错误则汇总到激活期间的 `ZeroException` 中。
- 运行时和调度器自启动时就已存在。其他服务由依赖它们的声明、注入或首次访问触发创建。例如，安装命令会加载消息目录。只使用信号的插件不会打开消息目录、界面服务或数据存储。
- 首次创建界面服务、首次调用 `data(...)` 或 `dataStore()` 创建数据存储、首次绑定未被发现的配置模型时，都必须在全局线程执行（`ZERO-5001`）。`messages()`、`items()`、`selection()`、`signals()` 和 `executors()` 可以在调用线程初始化。初始化后，各服务遵循各自的线程契约。
- `zero.config(T)` 在全局线程绑定未被发现的 `@ConfigFile` 模型，并将其纳入 `zero.reload()`。组件注入的配置模型必须通过 `builder.config(T)` 声明或由扫描发现，因为注入在激活期间发生。
- 一旦 `close()` 开始，尚未创建的可关闭服务将拒绝初始化并报告 `ZERO-5002`。已有服务会按正常顺序关闭。`@PreDestroy` 回调只能使用已经存在的服务。
- 如果声明导致激活失败，框架仍会回滚已完成的步骤，包括按需创建的数据存储或信号作用域。回滚会释放数据存储对 `.lock` 的锁。

### 2.8 临时监听器 [#28-temporary-listeners]

- `zero.listener(EventClass)` 返回 `ZeroListener.Builder`；`build()` 创建未注册的句柄，`register()` 安装。实现 `Listener` 的组件仍是长期监听器的首选。临时监听器用于下一次匹配事件、有限次数或带截止时间的事件。
- 每个匹配事件依次经过 filter 和 handler。filter 返回 `false` 时跳过 handler 并保持注册；handler 返回 `true` 时在本次事件后注销。`priority` 与 `ignoreCancelled` 直接映射到服务器注册。被 `ignoreCancelled` 跳过的事件不消耗监听器。
- `expiresAfter(Ticks)` 在持续时间结束且没有处理事件时注销。计时从 `register()` 开始，重新注册会重置，`unregister()` 会取消。
- `register()` 必须在全局线程执行（`ZERO-5001`）；构建、`unregister()` 和 `isRegistered()` 可在任意线程。filter 和 handler 在事件线程运行。
- filter 或 handler 抛出的 `RuntimeException` 会被记录并忽略，监听器保持注册，其他监听器继续运行。注册和注销都是幂等的；关闭后使用抛 `ZERO-5002`。
- 自定义 `Platform` 必须实现 `Platform#listenerRegistrar()`；内置 Paper/Folia 平台共享 `BukkitListenerRegistrar`。这是第九个平台端口（[ADR-0020](/docs/development/adrs/0020-temporary-listener-api)）。

### 2.9 执行上下文 [#29-execution-contexts]

- `zero.executors()` 返回 `ExecutionService`，也可通过构造器注入。`global()` 是 Paper 主线程或 Folia 全局区域线程；`async()` 是工作线程池；`region(location)` 拥有创建时捕获的区块；`entity(entity)` 跟随单个实体并在移除后 retired。没有 `main()`，也没有阻塞的 `join()/get()`。
- `Executor.execute` 和 `executeLater` 永远排队，即使 `isCurrent()` 为 true 也不会就地执行。`isCurrent()` 只报告当前线程是否拥有该上下文。Paper 上同步上下文在主线程返回 true；Folia 上各区域只在自己的 tick 线程返回 true；`async()` 恒为 false。
- `Executor.submit(Supplier)` 返回非阻塞 `Execution`。`then` 在产出上下文运行；`thenOn(Executor|Entity|Handle)` 在目标上下文运行；`onError` 在产出上下文运行并收到原始 cause。供应商必须返回非 null 值；用 `Optional` 表示不存在。回调失败以 `ZERO-5006`（或原 `ZeroException` 错误码）记录，不会让已完成的执行失败。
- `thenOn(Entity)` 跳过已 retired 的实体；`thenOn(Handle)` 在全局线程解析 handle 并跳过不存在目标，能拿到实时实体时应优先用实体重载。取消会取消上游任务并抑制尚未开始的成功回调，但不会中断已经运行的供应商。
- 提交时 region 世界已卸载会抛 `ZERO-5006`；关闭后提交抛 `ZERO-5002`。entity/region executor 只授予对应实体或区块的拥有权，不会让其他区域、全局配置、仓库、信号或跨实体状态变得安全。

## 3. 接入方式 [#3-access-modes]

选择一个发行包，并选择一种将它放入插件类路径的方式。Zero 是一个库。请将使用它的插件安装到服务端的插件目录。

| 发行包 | 服务端 | 平台入口 |
| --- | --- | --- |
| `UltiKits-Zero-Paper` | Paper 和 Folia（运行时检测 Folia） | `extends com.ultikits.zero.platform.paper.ZeroPlugin` |

| 方式 | 插件需要的改动 | 首次启动是否需要网络 | 是否可重定位 |
| --- | --- | --- | --- |
| Shade | 添加一个 `compile` 依赖和打包、重定位配置 | 否 | 是 |
| `plugin.yml` 的 `libraries` | 添加 `provided` 依赖和 YAML 中的构件坐标 | 缓存未命中时需要 | 否 |
| `paper-plugin.yml` 的 `loader` | 添加 `provided` 依赖、`PluginLoader` 和描述文件条目 | 缓存未命中时需要 | 否 |

同时使用 Shade 和服务端加载可能使同一个类出现在两条类路径上。库解析失败还可能导致 `onEnable` 根本无法运行。离线部署时，请用 Shade 将库打包进插件。服务端解析依赖时，必须能访问对应的已发布版本或可用的服务端缓存。

## 4. 类加载与重定位 [#4-class-loading-and-relocation]

- 使用 Shade 时，将 `com.ultikits.zero` 重定位到插件独有的包名下。将 Adventure、Gson、SnakeYAML 和 Paper 类型保留在服务端类路径上，以确保类型标识一致。
- 项目避免使用需要由 Shade 插件改写的包名字面量和服务描述文件。`PaperPlatform` 会探测服务端类 `io.papermc.paper.threadedregions.RegionizedServer`，这个类应保留原名。
- 消息目录由插件数据文件夹中的文件组成。随插件打包的默认文件必须在首次使用前复制到该目录。类重定位不会安装消息文件。
- 每个插件应私有地使用自己的 Zero。两个插件可以使用不同版本，但跨插件接口应避免传递 Zero 对象。共享类路径可能暴露来自另一个插件的类，从而破坏隔离。

## 5. 重载语义 [#5-reload-semantics]

在全局线程调用 `zero.reload()`。在其他线程调用会报告 `ZERO-5001`，关闭后调用会报告 `ZERO-5002`。运行时按以下顺序操作。

| 阶段 | 结果 | 失败时的行为 |
| --- | --- | --- |
| 消息目录 | 加载消息，必要时初始化消息服务。 | YAML 格式错误时保留旧目录。目录缺失或为空时清空所有消息。检查日志中的 `ZERO-5004`。 |
| 已绑定的配置 | 分别尝试重载每个已绑定模型，包括按需绑定的模型。 | 校验失败时保留旧值。`onReload()` 抛出异常时，新值已经写入模型，报告会记录失败。其他模型继续重载。 |
| 按键绑定的调度任务 | 重新解析 `periodKey` 或 `delayKey`，从新的初始延迟重新计时。 | 提供器失败时保留旧时间参数，并将 `ZERO-4103` 写入报告。只使用固定数值的任务继续按原计划执行。 |

`ReloadReport.configs()` 统计成功重载的模型数量。`messageEntries()` 统计当前生效的消息目录条目数。`failures()` 包含配置和调度的诊断信息。即使报告显示成功，日志中仍可能存在消息目录警告。

单独调用 `ConfigModel.reload()` 只影响该模型，绑定完成后会调用它的重载钩子。单独调用 `Messages.reload()` 只影响消息目录。这两种调用都不会重建容器、命令、数据仓库或界面会话。命令安装器会拒绝重复安装并报告 `ZERO-1201`。停用插件后，旧命令不再响应。要换用修改了声明的插件构建，请重启服务端。

## 6. 持久化与容量（JSON 后端 v1） [#6-persistence-and-capacity-json-backend-v1]

所有数据仓库操作都应在全局线程进行，包括读取和执行事务。仓库返回的结果包含实时实体。将工作交给异步任务前，先复制需要的普通数据值。

### 存储与查询 [#storage-and-queries]

- 默认情况下，每张表存储在 `plugins/<Plugin>/data/<table>.json` 中，表名须匹配 `[a-z0-9_]+`。`ZeroBuilder.data(...)` 可指定相对于插件文件夹的数据目录。同一时间只有一个数据存储实例能持有目录锁，另一个实例尝试打开同一目录会报告 `ZERO-3106`。
- 首次调用 `zero.data(Class)` 时加载整张表。查询中的第一个相等条件使用按需构建的内存列索引筛选候选行。没有相等条件时会扫描整表。筛选和排序完成后才会截取窗口、执行分页。
- 数据格式为 `{ "version": 1, "table": "...", "rows": [...] }`。旧版的裸数组会在写入时升级。缺少标识符时，`Entity<String>` 被分配 UUID 字符串，`Entity<Long>` 被分配当前最大值之上的下一个可用值。
- 建议每张表保持在 **10 万行或 50 MB 以内**，以先达到的限制为准。这是[原始设计记录](/docs/development/design-record)中的规划建议。接近该规模前请测量实际工作负载。Zero 仅内置 JSON 后端。详见[性能与容量](/docs/advanced/performance-and-capacity)。

### 写入与恢复 [#writes-and-recovery]

- 常规写入立即更新内存。单个异步写入器会合并等待处理的表写入。`flush()` 等待写入器完成，默认超时为五秒，可通过 `ZeroBuilder.dataFlushTimeout(...)` 调整。`close()` 同步写入所有已打开的表并释放锁。关闭时长不受 flush 超时限制。
- 一次事务只覆盖一个数据存储实例，禁止嵌套事务。回调抛出异常时，存储会恢复内存快照。回滚后需要重新获取实体。提交会标记待写入的表并等待刷新。提交后的刷新失败需要调查原因。多个文件之间没有崩溃时的原子性保证。
- 写入器先将临时文件强制刷入磁盘，再请求原子替换。如果文件系统不支持原子移动，就使用普通替换。损坏文件会被隔离为 `<table>.json.corrupt-<timestamp>`，同时记录 `ZERO-3102`。隔离成功后表以空状态启动。隔离失败则无法打开表。
- 新列缺失时采用实体的默认值。已有行中的未知列会被保留。重命名列、改变 ID 或切换后端时，需要规划手动迁移。
- `Items.encode` 和 `Items.decode` 对服务端提供的带版本信息的物品字节使用 Base64 编解码。受支持的数据迁移由 Paper 处理。这种持久化格式与具体服务端相关。

## 7. 版本与弃用 [#7-versioning-and-deprecation]

- 在 `0.x` 阶段，次版本发布可能改变源码或二进制兼容性。移除公共类型需要提供弃用说明、替代方案和[更新日志](/docs/development/changelog)条目。升级时，请阅读[迁移记录](/docs/development/deprecation)并重新编译。
- 从 1.0 开始，移除公共类型或成员需要发布新的主版本、添加 `@Deprecated(forRemoval = true)`、提供替代 API 和迁移记录，并至少提前一个次版本通知。移动、重命名或拆分公共类型时，还需要在过渡期内保留转发旧调用的兼容类。
- `-SNAPSHOT` 构建供 `main` 分支内部开发使用，接入示例使用正式发布版本。

## 8. 框架消息键 [#8-framework-message-keys]

框架回复优先使用插件消息目录。如果整个目录都不存在对应的键，框架会提供英文回退文本。下列键由框架保留。

| 键 | 占位符 | 使用场景 |
| --- | --- | --- |
| `command.processing` | — | `@Async` 路由执行前 |
| `command.cooldown` | `seconds` | `@Cooldown` 拒绝调用时 |
| `command.error` | `code`、`message` | 所有命令失败回执 |
| `command.help.header` | `command`、`description` | 自动生成的根命令帮助 |
| `command.help.line` | `command`、`usage`、`description` | 自动生成的单条路由帮助 |
| `command.help.none` | — | 根命令下没有可见路由 |
| `command.busy` | `command`、`route` | `@UsageLimit` 拒绝调用时 |

默认界面标签采用普通英文文本。使用 `Confirm` 时，可通过 `Confirm.Builder.labels(...)` 传入本地化标签。

## 9. 非目标范围 [#9-non-goals]

- Spigot 及超出共用 Paper API 基线的服务端版本。
- 自动推断所有权或隐式线程跳转，从而掩盖 Folia 的区域边界；区域和实体工作必须使用显式的 `zero.executors()` 上下文。跨版本 CraftBukkit 或 NMS 反射也不在范围内。
- 插件模块、云服务、控制面板、管理员命令、代理程序和 AOP 事务。
- 内置经济、传送、邮件或通知服务。可参考[实用示例](/docs/cookbook)在自己的插件中实现这些功能。
- 1.0 版本中的响应式声明式 GUI、bStats 和独立测试工具包。
