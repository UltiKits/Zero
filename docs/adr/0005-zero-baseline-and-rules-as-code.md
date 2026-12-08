# ADR-0005: Zero baseline and rules as code

> English summary: the repository has no structure baseline; every violation fails the build;
> exceptions exist only as an ADR plus an expiring debt row; rules are executable, owned and capped.

- 状态：accepted
- 日期：2026-12-08
- 决策者：maintainer
- 关联：`docs/ultikits-zero-design.md` §4；`GOV-Z01`–`GOV-Z04`；`docs/architecture/debt.md`

## 背景

父项目 UltiTools 用「基线只减不增」治理历史债务：仓库里保存当前违规计数，新增违规失败，已有违规
慢慢还。这个方法适合一个已经长大的代码库，但它也证明了一件事：一旦允许基线，边界会在一年内退化为
建议，因为「先合入、后还债」总是比「现在改设计」容易。

UltiKits Zero 是全新项目，没有历史债务，也没有理由继承这套机制。设计文档的原则是「新项目没有存量
债务，因此没有结构基线；任何违规直接失败」。问题只剩一个：规则如果不能执行，就只是文档。

## 决策

1. **仓库内不存在结构基线文件**；不接受 `structure-baseline.json` 或等价的「当前违规计数」。
2. **任何违规在 CI 直接失败**；没有「先合入、后还债」的路径。
3. **例外只能以 ADR + 债务行存在**：行内必须有 ID、规则、对象、原因、owner、创建版本、到期版本、
   退出条件；到期未清，`RepositoryPolicyTest` 失败，延期需要新 ADR。
4. **禁止宽泛排除**：排除粒度最多到单个类型或成员，不接受整个包、整个切片或「所有 public 方法」。
5. **规则上限 20 条**；新增规则必须先合并或删除一条旧规则，并写 ADR。规则编号不复用。
6. **规则新增即生效**：新规则合入的同一个 PR 必须让当前代码通过；不允许「新规则 + 基线」同时合入。
7. **每条规则有 owner、检查方式、阻断级别与退出条件**；没有 owner 的规则不接受。
8. **门禁必须自测**：每条 ArchUnit/源码规则至少有一个违规夹具，证明它确实会失败；空工程不能靠
   `failOnEmptyShould=false` 让检查器空转。
9. **结构报告是产物而不是台账**：`verify` 生成 `structure-report.md/json` 作为 PR 附件，报告本身
   不阻断（违规已由门禁阻断），趋势进入季度评审。

## 后果

- 正面：边界不会退化为建议；违规在合并前失败，而不是在一年后还债。
- 正面：例外可审计、可到期；`debt.md` 是唯一的欠账记录，M0 只有一条空骨架配置例外。
- 正面：规则可测试；`ArchitectureRuleSelfTest` 与 `SourceRulesSelfTest` 防止规则变成空转。
- 负面：早期开发会被规则打断，尤其是第一条公共 API 落地时；这是刻意选择的成本。
- 负面：20 条规则的上限意味着新增规则可能需要合并旧规则；规则设计需要更谨慎。
- 负面：自动化检查器本身需要维护；源码扫描的误报要通过精确化规则解决，而不是加排除。

## 替代方案

- **父项目的基线只减不增**：对已长大的代码库合理，但对零债务的新项目会立即打开「先欠后还」的口子。
- **只做人工评审**：规则会随评审者疲劳而漂移；父项目的经验已经证明不可持续。
- **引入 Checkstyle/PMD/Error Prone 全套**：会在早期制造大量与架构无关的噪音；先用 Spotless 统一格式，
  等规则稳定后再评估。

## 复核日期

2027-06-30（与季度架构评审同步；届时检查规则违规趋势、债务行数与例外到期情况）。
