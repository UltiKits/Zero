# ADR-0022: One Paper-family artifact and a platform-declaring `ZeroPlugin`

> English summary: `paper` absorbs `folia`; `UltiKits-Zero` and `UltiKits-Zero-Folia` disappear and
> a single `UltiKits-Zero-Paper` coordinate serves Paper and Folia with runtime backend detection.
> The platform entry interfaces are removed: `ZeroPlugin` (now in the paper platform package)
> declares its platform, and a future platform family adds its own base class instead of another
> interface. The repository gates move to a non-published `qa` module.

- 状态：accepted
- 日期：2026-12-14
- 决策者：maintainer / architecture owner
- 关联：`docs/ultikits-zero-design.md` §3.1、§3.2、§3.4；ADR-0001；ADR-0013；ADR-0014；ADR-0015；ADR-0019；`ARCH-Z02`、`ARCH-Z11`、`ARCH-Z22`

## 背景

ADR-0013 把 reactor 拆成十个模块与三个发布坐标，理由是「Paper 专有 / Folia 专有 / 共享
Bukkit / 平台无关数据」四种边界需要在编译期表达。`0.9.0` 的实现证明这个拆分只在打包层成立：

1. **API 只有一套。** `io.papermc.paper.threadedregions.scheduler` 随 `paper-api` 发布，Paper
   服务端自己实现为主线程 shim。`bukkit` 模块的 `ExecutionExecutors` 已经直接引用它，Paper
   产物本来就不「无 Folia API」。
2. **Folia 模块只有 281 行。** 其中 91 行是 `FoliaRuntimeBackend`，其余是入口接口、委托和
   文档；`FoliaPlatformImplementation` 除了一行 `PaperPlatform.create(plugin, new
   FoliaRuntimeBackend(plugin))` 全部委托。
3. **三个坐标服务于同一个运行时。** 通用坐标 = paper + folia 的并集；`-Folia` 坐标 = 同一个
   JAR。用户还要在 `implements UniversalPlatform` / `PaperPlatform` / `FoliaPlatform` 之间
   选择，而选择错误只会在运行时暴露。
4. **入口接口把平台声明放在了插件类上。** ADR-0015 用 `implements XxxPlatform` 换掉了构造器，
   但插件的生命周期仍由 `bootstrap` 的 `ZeroPlugin` 拥有，平台知识必须绕经 `api` 的
   `PlatformFactory` 才能到达组合根。

用户的目标是「Paper 家族一个坐标」，并且平台声明应当由基类承担：未来接入 PowerNukkitX 这类
平台时，插件继承的是另一个基类，而不是另一个接口。

## 决策

1. **`paper` 吸收 `folia`。** `com.ultikits.zero.platform.folia.*` 源码、测试与包名整体迁入
   `paper` 模块；`folia` 模块从 reactor 删除，`distribution/folia` 与 `distribution/universal`
   一并删除。
2. **只发布 `com.ultikits:UltiKits-Zero-Paper`。** 它是自包含 shaded JAR，同时携带 Paper 与
   Folia 后端，并在启动时探测 `io.papermc.paper.threadedregions.RegionizedServer` 选择后端。
   sources 与 javadoc 附件从 universal 移到该坐标。
3. **删除三个入口接口。**
   - `UniversalPlatform` 与其探测类 `UniversalPlatforms` 删除，探测移入
     `PaperPlatform`（`PaperPlatforms`）。
   - `PaperPlatform`、`FoliaPlatform` 从接口改为 `final` 工厂类，只保留静态
     `create(JavaPlugin)` / `create(JavaPlugin, RuntimeBackend)`；不再能被 `implements`。
   - `PlatformFactory` 保留为「自带平台」的渐进接入点（ADR-0019 的单参数 builder 仍需要它）。
4. **`ZeroPlugin` 承担平台声明。** 该类从 `bootstrap` 移到 `com.ultikits.zero.platform.paper`，
   `platform()` 默认返回 `PaperPlatform.create(this)`，因此在 Folia 上自动选择区域化后端。
   插件类只写 `extends ZeroPlugin`。
5. **未来平台用基类扩展。** 另一个平台家族（例如 PowerNukkitX）提供自己的
   `XxxZeroPlugin extends ZeroPlugin`（或复用组合根抽象），而不是扩展 `PlatformFactory`。
   为此 `bootstrap` 的编译期约束不变：它只依赖 `api`/`kernel`，不知道任何平台实现。
6. **依赖方向随之调整。** `paper → bootstrap → api → kernel`，`paper → bukkit → data → api`。
   `bootstrap` 仍然是抽象的组合根；平台实现依赖它，而不是反过来。`ARCH-Z22`
   （bootstrap 编译期不含实现模块）保持不变。
7. **架构测试迁入 `qa` 模块。** `qa` 不发布、不产出生产类，承载 `ArchitectureTest`、
   `SourceRulesTest`、`RepositoryPolicyTest`、`DependencyPolicyTest`、`ApiIndexTest`、
   `DocumentationConsistencyTest`、`CoverageGateTest`、`StructureReportIT`、`PublishArtifactIT`
   与 `RelocationIT`。架构测试不再寄居在发布物里。
8. **版本记为 `0.9.0` 的破坏性结构变更。** 坐标、入口类型、`ZeroPlugin` 包名与模块拓扑同时
   变化；迁移方式写入 `COMPATIBILITY.md` 与 `docs/releases/0.9.0.md`。

本 ADR 取代 ADR-0013 的「十模块 / 三产物」拓扑与 ADR-0015 的入口接口决策；ADR-0014 的
`Platform` SPI 与显式注入仍然有效。

## 后果

- 正面：用户只面对一个坐标和一种声明方式，选错产物导致的运行时差异消失。
- 正面：模块数从 10 降到 8（`kernel`、`api`、`data`、`bukkit`、`bootstrap`、`paper`、`qa`、
  `distribution/paper`），发布物从 3 个降到 1 个，sources/javadoc 只维护一份。
- 正面：Folia 支持不再是「另一个产物」，而是 `PaperPlatform` 的运行时分支，测试与文档只有
  一条主线。
- 负面：Paper 用户会下载 91 行 Folia 后端代码（每个 JAR 约几 KB）。
- 负面：`implements UniversalPlatform/PaperPlatform/FoliaPlatform` 的插件必须改继承基类，
  且 `ZeroPlugin` 的 import 变为 `com.ultikits.zero.platform.paper.ZeroPlugin`。
- 负面：`bootstrap` 的集成测试必须搬到 `paper`，否则 `paper → bootstrap` 与
  `bootstrap(test) → paper` 会形成 reactor 环；组合根的端到端覆盖因此位于平台模块。
- 中性：`qa` 模块晚于 `distribution/paper` 构建，`PublishArtifactIT` 依赖已产出的 shaded JAR；
  单独 `-pl qa` 需要先构建发行物。

## 替代方案

- **保留三坐标，只合并源码。** 可以把 `folia` 源码并进 `paper`，但仍发布三个坐标；产物内容
  相同，只会让用户继续在三个等价依赖之间选择，没有解决问题。
- **保留三个入口接口，只合并产物。** 改动最小，但 `implements` 与「平台声明由基类承担」的
  目标冲突，且 `UniversalPlatform` 与自动探测的 `PaperPlatform` 语义重复。
- **把 `bootstrap` 并入 `paper`。** 可消除依赖方向调整，但会丢掉 `ARCH-Z22` 的抽象保证，
  未来接入非 Bukkit 平台时无法复用组合根。
- **保留 universal 坐标并把 `-Paper`/`-Folia` 作为别名。** 需要三个坐标继续发布同样的字节，
  维护成本不变，收益为零。

## 复核日期

2027-06-30（与下一次平台矩阵盘点同步：复核 `UltiKits-Zero-Paper` 的下载量、Folia 后端在
Paper 上的探测成本、以及第二个平台家族出现时是否需要抽出 `AbstractZeroPlugin`）。
