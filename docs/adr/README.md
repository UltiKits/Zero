# Architecture decision records

Status: active. Owner: architecture owner. Review: each new ADR and each release.

Each ADR records exactly one structural decision. Merging an ADR marked `accepted` records the
decision; reversing it requires a new ADR that supersedes the old one, not an edit to history.

## Index

| ADR | Decision | Status |
| --- | --- | --- |
| [0001](0001-four-layers-and-eight-slices.md) | Four layers and eight slices; `.internal` is implementation, not API | accepted |
| [0002](0002-adventure-as-text-vocabulary.md) | Adventure value types are allowed in `kernel`; runtime text machinery is not | accepted |
| [0003](0003-controlled-platform-types.md) | A closed allowlist of platform types may appear in public signatures | accepted |
| [0004](0004-one-artifact-four-modules.md) | Four reactor modules, one shaded published artifact with a flattened POM | accepted |
| [0005](0005-zero-baseline-and-rules-as-code.md) | No structural baseline; violations fail; exceptions need an ADR and an expiring debt row | accepted |
| [0006](0006-bootstrap-internal-access.md) | The composition root may import lower-layer internals; no other slice may | accepted |

## Format

```markdown
# ADR-NNNN: Title

> English summary: one sentence stating the binding decision.

- 状态：proposed / accepted / superseded by ADR-XXXX / rejected
- 日期：YYYY-MM-DD
- 决策者：owner
- 关联：`docs/ultikits-zero-design.md` §X；rule IDs

## 背景
## 决策
## 后果
## 替代方案
## 复核日期
```

## Rules

- One decision per record. Split a record that needs two independent decisions.
- State what becomes binding; list what becomes harder, not only what becomes easier.
- Link the governing section of the seed design so a reader can find the evidence.
- Every ADR has a review date. A review that finds the decision still valid updates the date and the
  evidence without rewriting the decision.
- `superseded` records stay in the tree and keep their number.
- A structural pull request names its ADR in the description; `GOV-Z01` tracks the automated check,
  which arrives with the API index in M1.
