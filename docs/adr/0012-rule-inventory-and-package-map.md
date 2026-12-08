# ADR-0012: Raise the rule budget to 26 and make the current-state documents authoritative

> English summary: the rule budget moves from 20 to 26 so the five slice invariants and `GOV-Z05`
> that the build already enforces are registered instead of undocumented, and the shipped package
> and port inventory becomes a current-state document rather than something inferred from the
> historical seed design.

- 状态：accepted
- 日期：2026-12-09
- 决策者：maintainer / architecture owner
- 关联：`docs/ultikits-zero-design.md` §4.1、§4.2、§7.1；ADR-0005；`docs/architecture/rules.md`；`docs/architecture/current-tree.md`

## 背景

ADR-0005 第 5 条规定「规则上限 20 条」，设计文档 §4.1 与 §7.1 的 `R-10` 也沿用这个数字。但仓库
实际执行的规则目录已经增长到 26 条：

- `ARCH-Z17`（命令声明在注册前校验）、`ARCH-Z18`（配置先校验后变更）、`ARCH-Z19`（物品快照可逆）、
  `ARCH-Z20`（数据声明校验、损坏隔离、原子写）、`ARCH-Z21`（UI 点击取消与会话清理）——这五条随
  `0.1.0`–`0.3.0` 的切片实现落地，各有破坏性夹具或契约测试；
- `GOV-Z05`（发布、Javadoc、覆盖率门禁在 tag 与 `main` 上运行）。

`docs/architecture/rules.md` 已经按 26 条登记，`DocumentationConsistencyTest` 甚至禁止规则页回到
「rule budget is 20」的措辞。也就是说：执行层与治理层已经按 26 条运行了三个版本，只有 ADR 与设计
文档还停在 20。这是真实的三方不一致，不是措辞差异。

同一轮审计还发现包树的同类问题：设计 §3.5/§3.10 列出七个端口，其中 `CommandInstaller`
（`game.command.spi`）与 `ConfigCodec`（`kernel.config.spi`）从未发布；`kernel.data.spi` 与
`game.command.spi` 只剩一个 `package-info.java`，却由 `RepositoryPolicyTest` 强制要求存在。
`docs/README.md` 又明确规定「不按实现改写种子设计」，于是「设计说什么」和「代码有什么」之间
没有一个可引用的当前事实文档。

## 决策

1. **规则预算从 20 提高到 26。** `docs/architecture/rules.md` 的 26 条成为正式目录；`ARCH-Z17`–
   `ARCH-Z21`、`GOV-Z05` 在此登记，每条必须有 owner、检查方式和退出条件（见 `rules.md` §1）。
   本 ADR 取代 ADR-0005 第 5 条，ADR-0005 其余条款继续有效；设计文档保持历史记录，不再按实现改写。
2. **当前事实以三份文档为准：** `PROJECT.md`（不变量与流程）、`docs/architecture/rules.md`
   （规则与门禁状态）、新增的 `docs/architecture/current-tree.md`（实际包树、端口清单、设计-实现
   差异与偏移台账）。读到种子设计与上述文档冲突时，以上述文档与 ADR 为准。
3. **删除从未发布的占位契约包。** 移除 `kernel.data.spi`、`game.command.spi` 两个空包与
   `platform.paper.internal`、`platform.data.internal` 两个空实现包；`RepositoryPolicyTest` 的
   契约包清单同步。数据存储端口是 `kernel.data.DataStore`，命令注册由 platform 适配器 +
   composition root 完成；两者都不再以空包暗示存在一个不存在的端口。
4. **本 ADR 不改变运行时行为。** 不新增层、切片、模块、公共类型、依赖或错误码；只修正治理文档、
   包标记和门禁清单。

## 后果

- 正面：规则目录、规则预算和门禁清单重新自洽；新增规则时不再需要先解释「为什么文档说有 26 条而
  ADR 说 20 条」。
- 正面：端口清单有唯一事实来源；读者不会因为 `game.command.spi` 的空包而以为存在一个可替换的
  命令安装端口。
- 负面：规则上限的约束从 20 放宽到 26，治理疲劳的风险相应上升；`rules.md` §5 的「新增规则必须
  合并或删除旧规则」仍然生效，下一次增长需要新的 ADR。
- 负面：删除两个 `.spi` 空包、四个 package-info 属于对已发布树的包级清理；它们不含类型，不影响
  任何编译期或运行期契约。
- 中性：设计文档 §3.5/§3.10 继续描述七个端口的历史意图；差异由 `current-tree.md` §3 解释。

## 替代方案

- **把 `ARCH-Z17`–`ARCH-Z21` 降级为「切片不变量」，维持 20 条预算。** 会释放五个编号，但需要把
  已经进入 `rules.md`、债务台账和评审清单的规则重新解释一遍，且 `DocumentationConsistencyTest`
  明确禁止回到 20；收益只是数字好看。
- **按设计实现 `CommandInstaller` 与 `ConfigCodec` 端口。** 命令编译与 YAML 编辑都需要 Paper 类型
  （`CommandSender`）或平台适配器状态，把编译结果提升为 `game.command` 的公共值类型会扩大公共面并
  引入一个没有第二个实现的抽象；Brigadier 后端（设计 `Q-12`）尚未决策。
- **继续不改文档，接受三方不一致。** 直接违反 `PROJECT.md` §6「一个事实一个地方」与 ADR-0005 的
  可审计要求。

## 复核日期

2027-06-30（与下一次公共面盘点、v1.1 数据/命令运行时评估同步；届时复核 26 条是否仍然必要，以及
五个切片不变量是否应合并为更少的规则）。
