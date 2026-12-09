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
| [0007](0007-data-slice-and-async-json.md) | Data contracts live in `kernel.data`; the JSON backend is a platform adapter with an async writer | accepted |
| [0008](0008-ui-dialog-and-item-mechanism.md) | Paper dialogs are the UI mechanism; item rendering stays in `game.item` under a narrow exception | accepted |
| [0009](0009-release-and-publishing.md) | Maven Central is the release channel; releases are version-agnostic and signed | accepted |
| [0010](0010-api-budget-and-v02-surface.md) | The public-type budget is 100; `0.2.0` adds `ClickKind` and `LocaleResolver` and fills the designed API gaps | accepted |
| [0011](0011-0.4.0-entry-surface-and-policy-additions.md) | `0.4.0` adds five public types and `Zero.reload()` to close deferred developer-experience gaps; the layers, slices, modules and allowlist stay unchanged | accepted |
| [0012](0012-rule-inventory-and-package-map.md) | The rule budget is 26 and the current-state documents (rules, current tree) govern the shipped package and port inventory | accepted |
| [0013](0013-ten-modules-three-artifacts.md) | Ten leaf modules under `distributions/`, three published artifacts, and the `game→api`/`platform.data→data`/`bukkit`/`paper`/`folia` package renames | accepted |
| [0014](0014-platform-spi-and-explicit-injection.md) | The composition root depends on the `Platform` SPI only; `Zero.builder(plugin, platform)` and `ZeroPlugin.platform()` inject the implementation explicitly | accepted |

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
- A structural pull request names its ADR in the description; `GOV-Z01` remains the automated
  reference check tracked by the rule inventory.
