# ADR-0010: Raise the public-type budget to 100 and fill the 0.2.0 API gaps

> English summary: The public-type budget moves from 60 to 100 so that four designed-but-missing
> conveniences (item stack codecs, query operators, UI click kinds/dynamic menus and locale
> resolution) can land as `0.2.0` API without inflating the surface for its own sake.

- 状态：accepted
- 日期：2026-12-08
- 决策者：API owner / maintainer
- 关联：ADR-0005；`docs/ultikits-zero-design.md` §0.3、§5.7、§5.9、§8.2、§9 `Q-10`；`ARCH-Z07`

## 背景

`0.2.0` 的公共面是 59 个顶层类型，预算为 60（种子设计 §0.3、§8.2、`Q-10`）。对照 UltiTools 的
日常能力后，有四处缺口同时满足三个条件：设计已经承诺、实现遗漏、且不引入依赖或新模块：

1. `Items.encode`/`decode` 在种子设计 §5.7 明确列出，但只有 `render`/`read`；消费插件无法把任意
   `ItemStack` 持久化到自己的数据表。
2. `Query` 在种子设计 §5.8 承诺「条件/排序/分页」，实现只有等值条件；UltiTools 的 `Query` 提供
   `ne/gt/gte/lt/lte/in`。
3. UI 的 `Button` 只有 `Consumer<Player>`，无法区分左右键与 Shift；动态菜单只能关闭后重开。
4. `Messages` 只能按单个 `Player` 的 locale 渲染；广播给转发 audience 时会统一使用 fallback，
   且 locale 解析不可注入。

这些能力大部分可以加在既有类型上（方法级增量），但仍需要两个新的顶层类型：`ClickKind` 与
`LocaleResolver`。若维持 60 的预算，任何一项都会立刻触顶，1.0 之前再无余量处理兼容性壳或
v1.1 适配。

## 决策

1. `ApiIndex.MAX_TYPES` 从 **60 提高到 100**；`compatibility/api-index.json` 的 `maxTypes` 与
   `typeCount` 由生成器维护，仓库不手写类型数量。
2. `0.2.0` 新增两个顶层类型：`com.ultikits.zero.game.ui.ClickKind` 与
   `com.ultikits.zero.game.text.LocaleResolver`；其余缺口以既有类型上的方法或嵌套类型表达
   （`Form` 的字段、`Query.Op`），不扩大顶层面。
3. 不为本次补齐新增平台类型（ADR-0003 的 allowlist 不变）、不新增运行时依赖、不新增模块、
   不新增根包类型、不新增 `ZERO-*` 错误码。
4. 类型预算的用途是**上限**而不是目标：每个 minor 只按缺口使用余量，`1.0` 前每个 release 复核
   一次余量；超过 100 仍需要新的 ADR。
5. 设计文档中标记为 `v1.1` 的 JDBC、Grid、`@PlayerCache`、Testkit、配置绑定冷却/调度继续延后，
   不因预算提高而自动纳入。

## 后果

- 正面：`0.2.0` 能补齐「已有设计承诺、实现缺失」的公开面，而不必等到 1.0 或拆出附加 artifact。
- 正面：`ClickKind` 与 `LocaleResolver` 各自消除一类消费方临时桥接代码（Bukkit `ClickType`
  泄漏、按玩家语言的手工映射）。
- 负面：类型预算的约束变弱；用 ADR 与每 release 的复核替代原先「60 顶格」的强压力。
- 负面：`Form.Field` 从记录改为 sealed 接口、`Button.action()` 移除、`Query.Condition` 组件变化，
  属于 `0.2.0` 的破坏性变更，必须进入 `docs/deprecation.md` 与 release notes。
- 中性：实际落点为 **61/100**；余量 39 留给 v1.1 的适配器与兼容性壳，而不是鼓励新增便利方法。

## 替代方案

- **保持 60 并要求拆分 artifact / 单独发布 kernel**：被 ADR-0004 否决（一个发布物、零传递依赖）。
- **把两个新类型塞进既有类型做嵌套**：`LocaleResolver` 可嵌套但会迫使 `ZeroBuilder` 引用一个
  内部嵌套接口，可读性差；`ClickKind` 嵌套在 `Button` 会让 `Button.of(...)` 的签名变成
  `BiConsumer<Player, Button.ClickKind>`，违背「一个概念一个名字」。
- **把缺口全部推到 1.0**：与用户对 0.2.0 的验收目标冲突，且会让 `0.2.0` 的「hardening」标签
  掩盖真实的 API 空洞。

## 复核日期

2027-06-30（与下一次公共面盘点、v1.1 数据后端评估同步）。
