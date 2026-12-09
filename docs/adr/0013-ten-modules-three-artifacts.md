# ADR-0013: Ten modules, three published artifacts, and package renames

> English summary: the reactor is split into ten leaf modules under a shared `distribution/`
> aggregator; `kernel` keeps its name, `game` becomes `api`, `platform.data` becomes `data`, the
> Paper adapters split into `bukkit`/`paper`/`folia`, and three self-contained artifacts are
> published: `UltiKits-Zero`, `UltiKits-Zero-Paper` and `UltiKits-Zero-Folia`.

- 状态：accepted
- 日期：2026-12-09
- 决策者：maintainer / architecture owner
- 关联：`docs/ultikits-zero-design.md` §3.1、§3.2、§3.4；ADR-0001；ADR-0004；ADR-0007；ADR-0014；`ARCH-Z02`、`ARCH-Z11`

## 背景

`0.4.0` 的 reactor 只有四个模块：`ultikits-zero-kernel`、`ultikits-zero-game`、
`ultikits-zero-platform`、`ultikits-zero-distribution`。`platform` 同时包含
JSON 存储、纯 Bukkit 适配器和 Paper Dialog API，一个发布物承载全部内容，Folia 与 Spigot 都是明确
的非目标。这个形状在「只支持 Paper」时是合理的，但它把两种需求绑死了：

1. **多平台。** Folia 复用 Paper 的命令、配置、文本、物品与 Dialog，但必须替换调度与全局线程判定；
   `BukkitScheduler` 在 Folia 上不可用。一个 `platform` 模块无法表达「共享的 Bukkit 部分」与「平台
   专有的调度/对话框」之间的边界。
2. **可选发布物。** 只想要 Paper 的插件作者不应被迫接受 Folia 代码；只想要 Folia 的服务器不应下载
   Paper 调度器。同时，通用产物仍需要一个坐标和一次自动选择。

把 `platform` 按「纯 Bukkit」「Paper 专有」「Folia 专有」拆开，并把 `platform.data` 提成独立模块，
可以让编译期依赖图直接表达这些边界，而不是靠文档约定。

## 决策

1. **十个叶子模块 + 一个 `distribution/` 聚合器。** 目录与 artifactId：
   `kernel`、`api`、`data`、`bukkit`、`paper`、`folia`、`bootstrap`，以及
   `distribution/universal`、`distribution/paper`、
   `distribution/folia`。`distribution/pom.xml` 是 `packaging=pom` 的聚合器与共享
   父 POM，自身继承 `maven.deploy.skip=true`；只有三个子模块覆盖为 `false`。
2. **包名随模块改名。** `com.ultikits.zero.game.*` → `com.ultikits.zero.api.*`；
   `com.ultikits.zero.platform.data.json.internal` → `com.ultikits.zero.data.internal`；纯 Bukkit
   适配器进入 `com.ultikits.zero.bukkit.<slice>.internal`；Paper 专有代码保留
   `com.ultikits.zero.platform.paper.*`；Folia 使用 `com.ultikits.zero.platform.folia.*`。
   `kernel` 包名不变。平台入口公共类位于 `com.ultikits.zero.platform.{paper,folia,universal}`。
3. **三个发布坐标。**
   - `com.ultikits:UltiKits-Zero`：通用产物，shade 全部模块，运行时在 Paper/Folia 之间选择；
   - `com.ultikits:UltiKits-Zero-Paper`：shade `paper`（含 `bukkit`、`data`、`bootstrap`）链；
   - `com.ultikits:UltiKits-Zero-Folia`：shade `folia`（含 `paper` 与共享链）链。
   三个产物的 flattened POM 都必须无 parent、无 dependencies、无 repositories；JAR 只含
   `com/ultikits/zero/` 类，且平台产物不得夹带排他平台类。
4. **模块依赖方向。** `bootstrap → api → kernel`；`data → api, kernel`；`bukkit → data, api, kernel`；
   `paper → bukkit, data, api, kernel`；`folia → paper, bukkit, data, api, kernel`。只有三个
   distribution 依赖 `bootstrap` 与各自平台链。`data` 依赖 `api` 仅因为异步写入需要 `Scheduler`
   端口，这是已知的、可替换的最小依赖。
5. **发布物内容策略。** universal 附加 sources 与 javadoc；Paper/Folia 产物只发布主 JAR + POM，
   完整 API 文档由 universal 的聚合 Javadoc 与仓库内 sources 覆盖。这是一个可逆的构建决定，不改变
   运行时契约。
6. **版本为 `0.5.0`，并记录为破坏性结构变更。** 模块坐标、包名与入口签名同时变化，迁移表写入
   `COMPATIBILITY.md`、`docs/deprecation.md` 与 `docs/migration/ultitools.md`。

本 ADR 取代 ADR-0004（四模块/单产物）；修订 ADR-0001 的模块拓扑与 ADR-0007 的数据实现位置。层与
切片本身不新增：`data`、`bukkit`、`paper`、`folia` 都归入 `platform` 层。

## 后果

- 正面：编译期依赖图直接表达「共享 Bukkit / Paper 专有 / Folia 专有 / 平台无关数据」四种边界；
  新增平台只需要新模块与新 distribution，不修改 `bootstrap`。
- 正面：插件作者按需选择产物；通用产物保留单一坐标与自动选择。
- 正面：`data` 不再被 Paper 类型污染，可以独立测试，也为将来的 JDBC 后端留出位置。
- 负面：十个模块的构建配置、Javadoc 聚合、覆盖率聚合与发布资产数量都增加。
- 负面：包名与坐标改名是一次全量破坏；所有消费者必须改 import、改依赖坐标，并在 `ZeroPlugin`
  子类中声明平台。
- 负面：Paper/Folia 产物不单独发布 sources/javadoc，调试时需参考 universal 的文档。
- 中性：`distribution/` 只是一个目录分组与共享父 POM，不是运行时层；它不发布自身。

## 替代方案

- **保持单平台并继续拒绝 Folia。** 成本最低，但用户明确要求多平台准备，且现有 `platform` 已经
  混合了三种边界，继续拖延只会让拆分更贵。
- **只拆 `bukkit`，`paper` 保留全部。** Folia 将无法复用 Paper 的 Dialog，或者必须复制一份 Dialog
  代码；这正是本 ADR 要消除的重复。
- **发布全部十个模块的 thin JAR。** 消费者需要声明多个坐标并自行对齐版本，与「一条依赖」的目标
  冲突；且 `kernel`/`api` 的公共面会被当成稳定契约。
- **三个 distribution 各自复制全部构建配置。** 可行但重复；`distribution/pom.xml` 的
  pluginManagement 已经承担 shade/flatten/failsafe 配置，子模块只声明依赖。

## 复核日期

2027-06-30（与下一次平台矩阵盘点同步：复核 Paper/Folia 基线、三个坐标的实际下载量、以及是否需要
为平台产物补上 sources/javadoc）。
