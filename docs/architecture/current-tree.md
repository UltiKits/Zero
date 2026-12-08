# Current tree, ports and drift log

Status: living document. Baseline: `0.4.0`. Owner: architecture owner. Review: every release and
whenever a package, port or gate changes.

This page is the **current-state** record of the shipped tree. The seed design
([`../ultikits-zero-design.md`](../ultikits-zero-design.md)) is the historical intent record and is
not rewritten to match the implementation; where the two differ, this page plus
[`rules.md`](rules.md), [`../../PROJECT.md`](../../PROJECT.md) and the accepted ADRs win. ADR-0012
records that policy.

## 1. Package map

Every package below exists in the repository today. "Marker" means the package holds only
`package-info.java`; the code lives in its `internal` subpackage.

| Layer | Slice | Package | Kind |
| --- | --- | --- | --- |
| bootstrap | entry | `com.ultikits.zero` | contract: `Zero`, `ZeroBuilder`, `ZeroPlugin` |
| bootstrap | entry | `com.ultikits.zero.bootstrap.internal` | composition root |
| kernel | runtime | `kernel.runtime` | contract (container types, diagnostics, error codes, annotations) |
| kernel | runtime | `kernel.runtime.spi` | port: `RuntimeBackend`, `TaskHandle`, `Affinity` |
| kernel | runtime | `kernel.runtime.internal` | container, scanner, ledger, scheduled tasks |
| kernel | command | `kernel.command` | contract: `ArgumentType` |
| kernel | command | `kernel.command.annotation` | contract: `@Command`, `@Subcommand`, `@Arg`, `@Sender`, `@Async`, `@Cooldown`, `@UsageLimit` |
| kernel | config | `kernel.config` | contract: `ConfigModel` and constraint annotations |
| kernel | config | `kernel.config.spi` | extension point: `ConfigConverter` |
| kernel | text | `kernel.text` | contract: `Text`, `Arg`, `MessageKey` |
| kernel | text | `kernel.text.spi` | port: `TextBackend` |
| kernel | data | `kernel.data` | contract and port: `DataStore`, `Repository`, `Query`, `Entity`, `Page` |
| game | command | `game.command` | contract: `CommandContext`, `SuggestionProvider` |
| game | text | `game.text` | contract: `Messages`, `LocaleResolver` |
| game | item | `game.item` | contract: `ItemSpec`, `ItemMarker`, `Items` |
| game | item | `game.item.spi` | port: `ItemRenderer` |
| game | ui | `game.ui` | contract: `Menu`, `Button`, `PagedMenu`, dialogs, `UiService` |
| game | ui | `game.ui.spi` | port: `UiBackend` |
| game | runtime | `game.runtime` | contract: `Scheduler`, `Ticks`, `ReloadReport` |
| platform | all | `platform.paper.<slice>.internal` | Paper adapters for `command`, `config`, `item`, `runtime`, `text`, `ui` |
| platform | data | `platform.data.json.internal` | JSON row store |
| platform | all | `platform.paper.<slice>` (`command`, `config`, `item`, `runtime`, `text`, `ui`) | marker |
| platform | data | `platform.data.json` | marker |

There is no public type in `platform`; `ApiIndexTest` fails if one appears outside `.internal`.
`kernel.data.spi`, `game.command.spi`, `platform.paper.internal` and `platform.data.internal` do not
exist: they held either a port that was never published or no code at all (ADR-0012).

## 2. Port inventory

Five ports ship. A port is listed only when a platform adapter implements it and a test can replace
it.

| Port | Declared in | Implemented by | Purpose |
| --- | --- | --- | --- |
| `RuntimeBackend` | `kernel.runtime.spi` | `platform.paper.runtime.internal` | scheduling, listener registration, logging |
| `TextBackend` | `kernel.text.spi` | `platform.paper.text.internal` | catalog loading, MiniMessage rendering, locale chain |
| `ItemRenderer` | `game.item.spi` | `platform.paper.item.internal` | `ItemSpec` → `ItemStack` |
| `UiBackend` | `game.ui.spi` | `platform.paper.ui.internal` | menus, dialogs, sessions |
| `DataStore` | `kernel.data` | `platform.data.json.internal` | row access, indexes, atomic commit |

Two port-shaped gaps are deliberate:

- **`CommandInstaller`** (designed in `game.command.spi`). A compiled command tree references
  `org.bukkit.command.CommandSender`, so a port would need a public value model in the `game` layer
  for something that has exactly one implementation. Registration stays in
  `platform.paper.command.internal`, constructed by the composition root (ADR-0006). A second
  backend is the Brigadier decision `Q-12`, which also has to define that model.
- **`ConfigCodec`** (designed in `kernel.config.spi`). YAML reading, comment-preserving writes and
  atomic saves are platform behaviour with no second implementation. Custom *value* types are covered
  by the `ConfigConverter` extension point, which is registration-based and does not need a codec
  port.

## 3. Design-to-implementation differences

| Seed design | Shipped | Reason |
| --- | --- | --- |
| `kernel.data.spi` holds `DataStore`/`Transaction` | both live in `kernel.data` | ADR-0007 moved the data contracts to the business layer; the store interface is the port |
| `game.command.CommandResult` | no such type | receipts come from the error code and the `command.error` catalog key; a result value had no consumer |
| `@Scheduled(periodKey/delayKey)` deferred to v1.1 | shipped in `0.4.0` | provider registration (`ZeroBuilder.scheduleTicks`) needs no cross-slice dependency and mirrors `@Cooldown(key)` |
| `platform.data.json` is a public package | implementation is `platform.data.json.internal` | the JAR exposes no adapter type; the 0.2.0 move made that explicit |
| `Menu#refresh` planned for v1.1 | `Button.refresh` + `UiService.update` | the refresh is a property of the click, not of the menu value |
| `ItemSpec.glint`, fluent `Query`, `Confirm.Answer` | `glow()`, immutable `Query` with `Op`, `Consumer<Player>` callbacks | implementation feedback recorded before 0.1.0 |
| seven ports | five ports | see §2 |

`game.item.Json` and `platform.data.json.internal.Json` are two copies of the same minimal codec.
They cannot be merged without either a new public type or a cross-slice `.internal` import, both of
which are forbidden; the duplication is accepted and the copies must change together.

## 4. Drift audit (2026-12-09)

Findings from the audit that produced this page. "Corrected" means the fix is in the same release.

| ID | Finding | Resolution |
| --- | --- | --- |
| D1 | ADR-0005 capped the rule set at 20 while `rules.md` enforced 26 with no superseding ADR | ADR-0012 raises the budget to 26 and registers `ARCH-Z17`–`ARCH-Z21`, `GOV-Z05` |
| D2 | `COMPATIBILITY.md` called the surface *provisional* while the API index and §7 of the same file say *experimental* | corrected to experimental; the API index is the single status source |
| D3 | `PROJECT.md` described cross-slice imports as `.spi`/`.annotation` only, which the design and the checks do not say | reworded to "the other slice's contract packages, never `.internal`" |
| D4 | `kernel.data.spi` and `game.command.spi` were empty but required by the policy test and claimed a port | packages deleted, policy list updated, port inventory in §2 |
| D5 | `game.command` package javadoc mentioned result values; platform package javadoc called itself implementation while holding no type | wording corrected, `platform.paper.internal`/`platform.data.internal` deleted |
| D6 | the required-document check hard-coded release notes for `0.2.0`/`0.3.0` and ignored `0.4.0` | the check now validates every file in `docs/releases/` and the current version |
| D7 | `docs/benchmarks.md` and the `libraries` sample README named `0.2.0` artifacts | updated to the current version |
| D8 | the data-side JSON codec carried a copy-pasted "for the item snapshot" comment | comment corrected; duplication recorded in §3 |
| D9 | the seed design's package tree was being read as current state | this page is the current state; the seed stays historical |
| D10 | all 66 public types are `experimental` and the promotion review never happens | recorded in §5 as a per-release review item; no status was changed in this batch |

No layer, slice, cyclic-dependency, `.internal` leakage, `Bukkit.*` or static-state violation was
found: `ArchitectureTest` and `SourceRulesTest` pass on the audited tree, and every public signature
was read for `.internal` leakage (none).

## 5. Per-release review

1. Re-run this audit and update §1–§4.
2. Review the API index statuses: a type that has been public for two minors with documentation and
   tests is eligible for `provisional` per the design state machine; record the decision either way.
3. Confirm the five ports are still accurate; a new port needs an ADR.
