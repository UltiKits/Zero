# ADR-0017: 引入 UltiTools Selection API（运行时选择面）

> English summary: UltiTools' selection API lands as a `runtime`-slice contract: ten public types,
> `Zero#selection()` and `Platform#selection()`, two controlled platform types (`EntityType` and
> `Chunk`) and a new `ZERO-5005` code, while the eight slices, the module graph, the zero-dependency
> rule and the static-state ban stay unchanged.

- 状态：accepted
- 日期：2026-12-10
- 决策者：API owner / maintainer
- 关联：`docs/ultikits-zero-design.md` §3.5、§3.7、§6.4、§6.5；ADR-0003；`ARCH-Z05`、`ARCH-Z09`、`ARCH-Z15`

## 背景

UltiTools 7.3 在 `com.ultikits.ultitools.selection` 下提供了一套选择 API：`Selection` 家族的
live/snapshot/single 三种形态、`Players`/`Entities`/`Chunks` 三个静态工厂，以及按 UUID 解析的
`PlayerHandle`/`EntityHandle` 与属性视图。它对「取附近玩家、按权限广播、遍历区块、对单个对象反复读写」
这类日常任务消除了手写循环、排序和线程判断，Zero 目前没有等价物。

直接复制会同时触碰三条本仓库的硬规则：

1. 静态工厂内部调用 `Bukkit.getOnlinePlayers()`/`Bukkit.isPrimaryThread()`，而 `ARCH-Z05` 只允许
   `platform` 与 `bootstrap` 调用 `Bukkit.*`；
2. `EntityType` 与 `Chunk` 出现在公开签名，不在 ADR-0003 的受控平台类型清单内（`ARCH-Z09`）；
3. 运行期错误必须统一为携带 `ErrorCode` 的 `ZeroException`（设计 §6.4），而 UltiTools 抛
   `IllegalStateException`。

同时，seed design §3.5 明确「稳定在 8 个切片」并写明「玩家查询不额外抽象端口」；§3.8.2 又要求
公开方法声明线程契约。因此迁移不能是文件级复制，需要一次受控的架构决策。

## 决策

1. **切片归属**：选择 API 属于 `runtime` 切片，不新增第 9 个切片。公共契约放在
   `com.ultikits.zero.api.runtime.selection`，纯 Java 选择代数（阶段求值、snapshot、single、empty）
   放在 `api.runtime.selection.internal`，Bukkit 访问放在
   `com.ultikits.zero.bukkit.runtime.selection.internal`。`Slices.ofPackage` 按 `runtime` 归类，
   `ARCH-Z03` 的同切片 internal 规则继续成立。
2. **实例入口**：新增 `Zero#selection()` 与 `Platform#selection()`。平台直接实现公共服务契约
   `SelectionService`（与 `Platform#scheduler()` 同构），**不新增 SPI 端口**，端口清单仍为 8 个；
   `ZeroRuntime` 在激活期创建一次并注册为可注入单例。没有静态工厂、静态注册表或 `getInstance()`。
3. **公共面**：新增 10 个顶层类型（`Selection`、`LiveSelection`、`SnapshotSelection`、
   `SingleSelection`、`Handle`、`PlayerHandle`、`EntityHandle`、`ReadOnlyProperty`、
   `NumericProperty`、`SelectionService`），公共类型预算从 73 增至 **83/100**。
4. **语义保真**：保留 live 每次重新查询、snapshot/first 冻结、filter/limit 调用顺序、确定性排序、
   仅在线玩家/仅已加载区块、半径 0 与超大半径分支、参数校验与缺席语义。
5. **线程与错误**：live 终态操作、handle 与属性访问要求服务器 global thread，违规抛
   `ZeroException(SELECTION_OFF_THREAD)`（新增 `ZERO-5005`）；snapshot/single 任意线程；工厂方法
   任意线程。该错误码进入错误目录并要求至少一个触发测试。
6. **受控平台类型**：按 ADR-0003 的追加程序，将 `org.bukkit.entity.EntityType` 与
   `org.bukkit.Chunk` 加入 API 索引的 `platformTypes`、签名扫描白名单与错误目录所在的现行文档；
   ADR-0003 的原始清单保持历史记录，由本 ADR 追加。
7. **不变项**：四层、八切片、十个模块、三个发布物、零第三方运行时依赖、根包三类型、规则预算 27、
   无 `ServiceLoader`/静态可变状态/运行期探测（Folia 探测仍唯一）。

## 后果

- 正面：普通 Paper/Folia 插件获得类型安全的选择面，不再手写玩家/实体/区块遍历、排序和线程判断；
  与 UltiTools 的迁移只需换入口（`zero.selection()`）并注意错误类型。
- 正面：语义与线程契约由 api 层的无服务器测试和 bukkit 层的 MockBukkit 测试共同固定。
- 负面：`Platform` 新增一个抽象方法，自定义 `Platform` 实现必须重新编译并实现它（0.x
  experimental，写入 `docs/deprecation.md` 的 0.6.0 段）。
- 负面：公共类型预算余量从 27 降到 17；后续 minor 需要更谨慎地使用余量。
- 负面：Folia 上仍只承诺 global thread，未实现 REGION/ENTITY 亲和；该限制写入
  `COMPATIBILITY.md` 与包 javadoc。
- 中性：新增一个 `ZERO-5xxx` 运行期错误码与对应的触发测试；不新增规则编号。

## 替代方案

- **照搬静态工厂**：违反 `ARCH-Z05` 与「无静态注册表」，且在 shade/重定位与多实例下不可靠。
- **新增第 9 个 `selection` 切片**：与 seed §3.5 的八切片稳定性冲突；选择是运行时机制，不是独立领域。
- **新增 `SelectionQueries` SPI 端口**：seed §3.5 明确不为玩家查询造端口；公开服务契约已能由平台直接实现，额外端口只会扩大公共面。
- **只迁移只读选择、不迁移 handle 写入**：与「搬过来」的目标不符，且 `teleport`/`health` 仍只用受控的 `Player`/`Entity` 类型。
- **为 `Chunk`/`EntityType` 造包装类型**：会新增两个顶层概念并迫使消费者做转换，成本高于把两个枚举/句柄类型加入受控清单。
- **沿用 `IllegalStateException`**：与设计 §6.4 的「运行期错误统一携带错误码」冲突，并失去按码检索的运维能力。

## 复核日期

2027-06-30（与下一次公共面盘点、Folia 亲和评估同步）。
