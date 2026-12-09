# Current tree, ports and drift log

Status: living document. Baseline: `0.5.0` (multi-platform architecture release). Owner: architecture
owner. Review: every release and whenever a package, port or gate changes.

This page is the **current-state** record of the shipped tree. The seed design
([`../ultikits-zero-design.md`](../ultikits-zero-design.md)) is the historical intent record and is
not rewritten to match the implementation; where the two differ, this page plus
[`rules.md`](rules.md), [`../../PROJECT.md`](../../PROJECT.md) and the accepted ADRs win. ADR-0012
records that policy; ADR-0013/0014 record the `0.5.0` topology and platform SPI.

## 1. Module map

| Layer | Module | Directory | Published |
| --- | --- | --- | --- |
| kernel | `kernel` | `kernel/` | no |
| api | `api` | `api/` | no |
| platform | `data` | `data/` | no |
| platform | `bukkit` | `bukkit/` | no |
| platform | `paper` | `paper/` | no |
| platform | `folia` | `folia/` | no |
| bootstrap | `bootstrap` | `bootstrap/` | no |
| distribution | `UltiKits-Zero` | `distributions/distribution-universal/` | **yes** |
| distribution | `UltiKits-Zero-Paper` | `distributions/distribution-paper/` | **yes** |
| distribution | `UltiKits-Zero-Folia` | `distributions/distribution-folia/` | **yes** |

`distributions/pom.xml` is an internal `pom` aggregator and shared build parent; it never deploys.
Dependency direction: `bootstrap → api → kernel`; `data → api, kernel`; `bukkit → data, api, kernel`;
`paper → bukkit, …`; `folia → paper, …`; distributions depend on `bootstrap` plus their platform
chain. `bootstrap` has no compile dependency on `data`/`bukkit`/`paper`/`folia` (`ARCH-Z22`).

## 2. Package map

"Marker" means the package holds only `package-info.java`; the code lives in its `internal`
subpackage. Public platform entry packages are the only exception to "no public platform type".

| Layer | Slice | Package | Kind |
| --- | --- | --- | --- |
| bootstrap | entry | `com.ultikits.zero` | contract: `Zero`, `ZeroBuilder`, `ZeroPlugin` |
| bootstrap | entry | `com.ultikits.zero.bootstrap.internal` | composition root |
| kernel | runtime | `kernel.runtime` | contract (container types, diagnostics, error codes, annotations) |
| kernel | runtime | `kernel.runtime.spi` | port: `RuntimeBackend`, `TaskHandle`, `Affinity` |
| kernel | runtime | `kernel.runtime.internal` | container, scanner, ledger, scheduled tasks |
| kernel | command | `kernel.command` | contract: `ArgumentType` |
| kernel | command | `kernel.command.annotation` | contract annotations |
| kernel | config | `kernel.config` | contract: `ConfigModel` and constraint annotations |
| kernel | config | `kernel.config.spi` | extension point: `ConfigConverter` |
| kernel | text | `kernel.text` | contract: `Text`, `Arg`, `MessageKey` |
| kernel | text | `kernel.text.spi` | port: `TextBackend` |
| kernel | data | `kernel.data` | contract and port: `DataStore`, `Repository`, `Query`, `Entity`, `Page` |
| api | entry | `api.entry` | composition SPI: `Platform` |
| api | runtime | `api.runtime` | contract: `Scheduler`, `Ticks`, `ReloadReport` |
| api | command | `api.command` | contract: `CommandContext`, `SuggestionProvider` |
| api | command | `api.command.spi` | port: `CommandInstaller` |
| api | config | `api.config.spi` | port: `ConfigBinder` |
| api | text | `api.text` | contract: `Messages`, `LocaleResolver` |
| api | item | `api.item` | contract: `ItemSpec`, `ItemMarker`, `Items` |
| api | item | `api.item.spi` | port: `ItemRenderer` |
| api | ui | `api.ui` | contract: `Menu`, `Button`, `PagedMenu`, dialogs, `UiService` |
| api | ui | `api.ui.spi` | port: `UiBackend` |
| platform | data | `data`, `data.internal` | JSON row store |
| platform | config | `bukkit.config`, `bukkit.config.internal` | YAML binding and comment-preserving writes |
| platform | command | `bukkit.command`, `bukkit.command.internal` | command compilation and CommandMap registration |
| platform | item | `bukkit.item`, `bukkit.item.internal` | `ItemSpec` → `ItemStack` |
| platform | runtime | `bukkit.runtime`, `bukkit.runtime.internal` | scheduler, listeners, player-cache cleanup |
| platform | text | `bukkit.text`, `bukkit.text.internal` | MiniMessage + YAML catalog |
| platform | ui | `bukkit.ui`, `bukkit.ui.internal` | chest menus, dialog seam, sessions |
| platform | entry | `platform.paper` | public `PaperPlatform` |
| platform | ui | `platform.paper.ui`, `platform.paper.ui.internal` | Paper dialog converter/presenter |
| platform | entry | `platform.folia` | public `FoliaPlatform` |
| platform | runtime | `platform.folia.runtime`, `platform.folia.runtime.internal` | regionized scheduler backend |
| platform | entry | `platform.universal` | public `UniversalPlatform` (in `distribution-universal`) |

`ApiIndexTest` allows public types in the platform layer only inside the three exact platform entry
packages; every other platform package rejects them. Internal package documentation and API status live in the
`package-info.java` files.

## 3. Port inventory

Eight ports ship. A port is listed only when a platform adapter implements it and a test can replace
it.

| Port | Declared in | Implemented by | Purpose |
| --- | --- | --- | --- |
| `Platform` | `api.entry` | `platform.paper`, `platform.folia`, `platform.universal` | creates every other port; the composition SPI |
| `RuntimeBackend` | `kernel.runtime.spi` | `bukkit.runtime.internal`, `platform.folia.runtime.internal` | scheduling, listener registration, logging |
| `TextBackend` | `kernel.text.spi` | `bukkit.text.internal` | catalog loading, MiniMessage rendering, locale chain |
| `ItemRenderer` | `api.item.spi` | `bukkit.item.internal` | `ItemSpec` → `ItemStack` |
| `UiBackend` | `api.ui.spi` | `bukkit.ui.internal` (with the Paper dialog presenter) | menus, dialogs, sessions |
| `DataStore` | `kernel.data` | `data.internal` | row access, indexes, atomic commit |
| `CommandInstaller` | `api.command.spi` | `bukkit.command.internal` | compile, validate and register commands |
| `ConfigBinder` | `api.config.spi` | `bukkit.config.internal` | bind a `@ConfigFile` model and reload it |

`Platform` owns the `Scheduler` facade; `UiBackend` owns `shutdown()`. A new port requires an ADR; the
`0.5.0` additions are recorded in ADR-0014.

## 4. Design-to-implementation differences

| Seed design | Shipped | Reason |
| --- | --- | --- |
| `kernel.data.spi` holds `DataStore`/`Transaction` | both live in `kernel.data` | ADR-0007 moved the data contracts to the business layer; the store interface is the port |
| `game.command.CommandResult` | no such type | receipts come from the error code and the `command.error` catalog key |
| `@Scheduled(periodKey/delayKey)` deferred to v1.1 | shipped in `0.4.0` | provider registration needs no cross-slice dependency |
| `platform.data.json` is a public package | implementation is `data.internal` | the JAR exposes no adapter type |
| `Menu#refresh` planned for v1.1 | `Button.refresh` + `UiService.update` | the refresh is a property of the click |
| `ItemSpec.glint`, fluent `Query`, `Confirm.Answer` | `glow()`, immutable `Query` with `Op`, `Consumer<Player>` callbacks | implementation feedback recorded before 0.1.0 |
| seven ports | eight ports | ADR-0014 adds `Platform`, `CommandInstaller` and `ConfigBinder`; `DataStore` and `TextBackend` stay |
| four modules, one artifact | ten leaf modules, three artifacts | ADR-0013 |
| Folia is a non-goal | `folia` module and `UltiKits-Zero-Folia` | ADR-0013; the seed stays historical |
| `bootstrap` constructs Paper adapters | `bootstrap` asks `Platform` | ADR-0014 |

## 5. Drift audit (2026-12-09)

Findings from the audit that produced this page. "Corrected" means the fix is in the same release.

| ID | Finding | Resolution |
| --- | --- | --- |
| D1 | ADR-0005 capped the rule set at 20 while `rules.md` enforced 26 with no superseding ADR | ADR-0012 raises the budget to 26 and registers the slice invariants; ADR-0014 raises it to 27 |
| D2 | `COMPATIBILITY.md` called the surface *provisional* while the API index and §7 said *experimental* | corrected; the API index is the single status source |
| D3 | `PROJECT.md` described cross-slice imports as `.spi`/`.annotation` only | reworded to "contract packages, never `.internal`" |
| D4 | empty `kernel.data.spi`/`game.command.spi` placeholder packages | deleted in `0.4.0`; `0.5.0` replaces `game.command.spi` with the real `api.command.spi` port |
| D5 | platform package javadoc called itself implementation while holding no type | marker packages rewrote their documentation |
| D6 | required-document check hard-coded release notes for specific versions | now validates every file and the current version |
| D7 | docs/benchmarks named outdated artifact versions | updated per release |
| D8 | data-side JSON codec had a copy-pasted comment | corrected |
| D9 | seed design package tree was read as current state | this page is the current state |
| D10 | all public types were `experimental` and the promotion review never happened | recorded in §6; no status changed |
| D11 | `0.4.0` docs said Folia was a non-goal while the requested `0.5.0` topology adds a Folia module | ADR-0013 records the change; the seed stays historical |
| D12 | the composition root imported Paper adapters while `0.5.0` requires a platform-agnostic `bootstrap` | ADR-0014 introduces `Platform` and explicit injection |
| D13 | per-module coverage would report bootstrap as uncovered because its integration tests exercise the whole tree | the integration tests moved into `bootstrap`, and `CoverageGateTest` sums every library module's JaCoCo report before enforcing one LINE threshold |
| D14 | the universal artifact needed a runtime platform choice without `ServiceLoader` or project package literals | `UniversalPlatform` probes the server's own Folia marker class; ADR-0014 records it as the only probe |

No layer, slice, cyclic-dependency, `.internal` leakage, `Bukkit.*` or static-state violation was
found: `ArchitectureTest` and `SourceRulesTest` pass on the audited tree.

## 6. Per-release review

1. Re-run this audit and update §1–§5.
2. Review the API index statuses: a type public for two minors with documentation and tests is
   eligible for `provisional` per the design state machine; record the decision either way.
3. Confirm the eight ports are still accurate; a new port needs an ADR.
4. Re-check the three published artifacts: size, isolation and the flattened POM.
5. Re-check the Folia marker class after every Paper/Folia baseline change.
