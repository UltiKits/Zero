# ADR-0001: Four layers and eight slices

> English summary: dependencies flow `bootstrap → platform → game → kernel`; ownership is expressed as
> eight slices orthogonal to layers; `.internal` packages are implementation, not API.

- 状态：accepted
- 日期：2026-12-08
- 决策者：maintainer
- 关联：`docs/ultikits-zero-design.md` §3、§8.1；`ARCH-Z01`–`ARCH-Z04`、`ARCH-Z12`

## 背景

UltiTools 用五层十一刀片组织一个服务端框架：`kernel`、`game`、`platform`、`api`、`distribution`，
外加模块、云、面板与管理命令。其中 `api` 是给外部插件连接用的静态门面，`distribution` 承担模块分发。
Zero 是库而不是宿主：消费者直接构造 `Zero`，不存在外部连接，也不存在模块分发。

如果只按层组织，`utils`/`manager` 会重新出现；如果只按切片组织，包级环会升级为切片级环。
因此需要两个正交的轴：层回答「谁能依赖谁」，切片回答「谁拥有变更」。

## 决策

1. **四层**：`kernel`（纯契约与机制）、`game`（插件作者契约）、`platform`（唯一允许 Bukkit/Paper
   机制的层）、`bootstrap`（组合根与入口）；依赖方向 `bootstrap → platform → game → kernel`。
2. **不设 `api` 叶层**：Zero 没有外部连接；对外 API 由 `kernel`/`game` 的契约包加 API 索引约束。
3. **不设 `distribution` 运维层**：消费者如何打包属于构建决定；`bootstrap` 已承担唯一组合根。
4. **八个切片**：`runtime`、`command`、`config`、`text`、`item`、`data`、`ui`、`entry`。切片是所有权，
   不是模块；一个切片可以跨多层，但每层代码遵守该层规则。
5. **`.internal` 是实现而不是「内部 API」**：跨切片只能导入契约包（根包、`.spi`、显式声明的
   `.annotation`）；`bootstrap` 是唯一允许导入 `platform.*.internal` 的消费者。
6. **层用 Maven 模块强制**：`kernel` 的 classpath 没有 `paper-api`，`game` 没有 `platform`，
   `platform` 没有 `bootstrap`。ArchUnit 负责切片、internal 与命名，模块依赖负责层。
7. **根包只放三个入口类型**：`Zero`、`ZeroBuilder`、`ZeroPlugin`；装配内部在 `bootstrap.internal`。

## 后果

- 正面：新增代码有唯一落点；评审可以指出违反的是哪条层/切片规则；`api` 不会膨胀成第二个 `utils`。
- 正面：层方向在 `mvn compile` 阶段失败，而不是靠人工评审或扫描器。
- 负面：四个模块带来构建配置、版本联动与 javadoc 聚合成本；这是 ADR-0004 的交易。
- 负面：迁移期需要同时维护契约包与 internal 包，任何「临时双包」都必须有删除日期。
- 负面：切片环无法完全由模块图表达，仍依赖 ArchUnit 与自测夹具。

## 替代方案

- **只分层不切片**：会得到新的 `utils`/`manager`，职责继续膨胀，变更所有权仍然缺失。
- **只切片不层**：包级环升级为切片级环，依赖方向不可执行。
- **保留五层并发布 `api`**：需要外部连接语义，而 Zero 明确没有宿主；`api` 会变成 god package。
- **单模块 + ArchUnit**：违规仍可编译通过，边界退化为建议；M0 的模块拆分是更强的约束。

## 复核日期

2027-06-30（与季度架构评审同步；若四模块成本超过收益，按 ADR-0004 的退出条件重新评估）。
