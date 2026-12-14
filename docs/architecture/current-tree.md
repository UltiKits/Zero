# Current tree, ports and drift log

Status: living document. Baseline: `0.9.0` (temporary listeners and execution contexts). Owner: architecture
owner. Review: every release and whenever a package, port or gate changes.

Use this map to locate the code for a change. The [original proposal](../ultikits-zero-design.md)
records the initial design. [Accepted decisions](../adr/README.md), [repository rules](../../PROJECT.md)
and [automated checks](rules.md) describe how that design evolved.

## 1. Module map

| Layer | Module | Directory | Published |
| --- | --- | --- | --- |
| kernel | `kernel` | `kernel/` | no |
| api | `api` | `api/` | no |
| platform | `data` | `data/` | no |
| platform | `bukkit` | `bukkit/` | no |
| platform | `paper` | `paper/` | no (shaded) |
| bootstrap | `bootstrap` | `bootstrap/` | no |
| gate | `qa` | `qa/` | no |
| distribution | `UltiKits-Zero-Paper` | `distribution/paper/` | **yes** |

`distribution/pom.xml` is an internal `pom` aggregator and shared build parent; it never deploys.
Dependency direction: `paper → bootstrap → api → kernel`; `paper → bukkit → data → api → kernel`.
The platform implementation depends on the composition root; `bootstrap` keeps no compile dependency
on `data`/`bukkit`/`paper` (`ARCH-Z22`). `qa` depends on every module at test scope, ships no
production classes and never publishes.

## 2. Package map

Short package names below are relative to `com.ultikits.zero`. A package ending in
`.internal` is an implementation detail. See the [public API index](../../compatibility/api-index.json)
for the full names of consumer types.

| Layer | Slice | Package | Kind |
| --- | --- | --- | --- |
| bootstrap | entry | `com.ultikits.zero` | contract: `Zero`, `ZeroBuilder` |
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
| api | entry | `api.entry` | composition SPI: `Platform`, `PlatformFactory` |
| api | runtime | `api.runtime` | contract: `Scheduler`, `Ticks`, `ReloadReport` |
| api | runtime | `api.runtime.execution` | contract: `ExecutionService`, `Executor`, `Execution` |
| api | runtime | `api.runtime.selection` | contract: `Selection` family, handles, `SelectionService` |
| api | runtime | `api.runtime.signal` | contract: `Signal`, `ReadOnlySignal`, `Ref`, `Subscription`, `SignalScope`, `AsyncSignal`, `AsyncValue` |
| api | runtime | `api.runtime.listener` | contract: `ZeroListener` and its builder |
| api | runtime | `api.runtime.spi` | port: `ListenerRegistrar` |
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
| platform | runtime | `bukkit.runtime`, `bukkit.runtime.internal` | scheduler, component and per-event listeners, player-cache cleanup |
| platform | runtime | `bukkit.runtime.execution`, `bukkit.runtime.execution.internal` | global/async/region/entity execution service |
| platform | runtime | `bukkit.runtime.selection`, `bukkit.runtime.selection.internal` | live player/entity/chunk queries and handles |
| platform | text | `bukkit.text`, `bukkit.text.internal` | MiniMessage + YAML catalog |
| platform | ui | `bukkit.ui`, `bukkit.ui.internal` | chest menus, dialog seam, sessions |
| platform | entry | `platform.paper` | plugin base class `ZeroPlugin` and the `PaperPlatform` factory |
| platform | ui | `platform.paper.ui`, `platform.paper.ui.internal` | Paper dialog converter/presenter |
| platform | entry | `platform.folia` | `FoliaPlatform` factory for the regionized backend |
| platform | runtime | `platform.folia.runtime`, `platform.folia.runtime.internal` | global region and asynchronous scheduler backend |

`ZeroPlugin` is the public entry base class. It declares its platform, which defaults to
`PaperPlatform.create(plugin)`; that factory probes the server and returns the Paper or the Folia
backend. `PaperPlatform` and `FoliaPlatform` are stateless factory classes, and `PlatformFactory`
remains the custom-platform seam. Public Java visibility in an internal package allows cross-module
wiring and carries no compatibility guarantee.

## 3. Port inventory

Nine ports ship. A port is listed only when a platform adapter implements it and a test can replace
it.

| Port | Declared in | Implemented by | Purpose |
| --- | --- | --- | --- |
| `Platform` | `api.entry` | `platform.paper` / `platform.folia` factories returning package-private implementations | creates every other port; the composition SPI |
| `RuntimeBackend` | `kernel.runtime.spi` | `bukkit.runtime.internal`, `platform.folia.runtime.internal` | scheduling, listener registration, logging |
| `TextBackend` | `kernel.text.spi` | `bukkit.text.internal` | catalog loading, MiniMessage rendering, locale chain |
| `ItemRenderer` | `api.item.spi` | `bukkit.item.internal` | `ItemSpec` → `ItemStack` |
| `UiBackend` | `api.ui.spi` | `bukkit.ui.internal` (with the Paper dialog presenter) | menus, dialogs, sessions |
| `DataStore` | `kernel.data` | `data.internal` | row access, indexes and per-file persistence |
| `CommandInstaller` | `api.command.spi` | `bukkit.command.internal` | compile, validate and register commands |
| `ConfigBinder` | `api.config.spi` | `bukkit.config.internal` | bind a `@ConfigFile` model and reload it |
| `ListenerRegistrar` | `api.runtime.spi` | `bukkit.runtime.internal` | register and remove one per-event callback |

`Platform` owns the `Scheduler`, `SelectionService` and `ExecutionService` facades; all three are
services the platform implements directly rather than SPI ports. `UiBackend` owns `shutdown()`.
`SignalScope` is the same
kind of composition-root service: the runtime creates the root scope, registers it as a component
and closes it, so the signal API adds no port. The temporary-listener registry is an `api.runtime`
implementation the composition root creates per instance; it is not a port, but it uses
`ListenerRegistrar` and one aggregate ledger entry. Since ADR-0019 the factory calls happen when a
slice is first needed: `runtime()`/`scheduler()` at construction, the other ports on the first
injection or accessor call. A new port requires an ADR; the `0.5.0` additions are recorded in
ADR-0014, the `0.6.0` entry in ADR-0015/0016, the selection API in ADR-0017, the progressive
entry in ADR-0019, the listener port in ADR-0020, the execution service in ADR-0021 and the single
Paper-family artifact in ADR-0022.

### Follow a declaration through the code

1. [ZeroPlugin](../../paper/src/main/java/com/ultikits/zero/platform/paper/ZeroPlugin.java) adds the
   main package. [ZeroBuilder](../../bootstrap/src/main/java/com/ultikits/zero/ZeroBuilder.java)
   collects explicit classes, optional scan prefixes and application settings.
2. [ZeroDeclarations](../../bootstrap/src/main/java/com/ultikits/zero/bootstrap/internal/ZeroDeclarations.java)
   combines explicit and discovered names for each declaration kind.
3. [ZeroRuntime](../../bootstrap/src/main/java/com/ultikits/zero/bootstrap/internal/ZeroRuntime.java)
   registers external services, binds configs, creates components and installs commands,
   listeners and scheduled tasks. Its registration ledger tracks cleanup.
4. [ZeroServices](../../bootstrap/src/main/java/com/ultikits/zero/bootstrap/internal/ZeroServices.java)
   initializes services on demand. [Lifecycle and rollback](../../website/content/docs/en/%28documentation%29/core-concepts/lifecycle.md)
   explains how shutdown handles partially initialized state.

## 4. Design-to-implementation differences

| Seed design | Shipped | Reason |
| --- | --- | --- |
| `kernel.data.spi` holds `DataStore`/`Transaction` | `kernel.data.DataStore` and its nested `Transaction` interface | ADR-0007 moved the data contracts to the business layer; the store interface is the port |
| `game.command.CommandResult` | no such type | receipts come from the error code and the `command.error` catalog key |
| `@Scheduled(periodKey/delayKey)` deferred to v1.1 | shipped in `0.4.0` | provider registration needs no cross-slice dependency |
| `platform.data.json` is a public package | implementation is `data.internal` | the JAR exposes no adapter type |
| `Menu#refresh` planned for v1.1 | `Button.refresh` + `UiService.update` | the refresh is a property of the click |
| `ItemSpec.glint`, fluent `Query`, `Confirm.Answer` | `glow()`, immutable `Query` with `Op`, `Consumer<Player>` callbacks | implementation feedback recorded before 0.1.0 |
| seven ports | nine ports | ADR-0014 adds `Platform`, `CommandInstaller` and `ConfigBinder`; `DataStore` and `TextBackend` stay; ADR-0020 adds `ListenerRegistrar` |
| four modules, one artifact | ten leaf modules, three artifacts | ADR-0013; the artifact count returns to one in ADR-0022 |
| Folia is a non-goal | `paper` carries both backends and `UltiKits-Zero-Paper` serves both | ADR-0022; the seed stays historical |
| `bootstrap` constructs Paper adapters | `bootstrap` asks `Platform` | ADR-0014 |
| the seed design says player queries are not abstracted behind an interface | `zero.selection()` exposes live player/entity/chunk queries and handles with a global-thread contract | ADR-0017; the seed stays historical |
| the seed design's `ZeroPlugin` example only overrides `configure(...)` and requires `scan(...)` | the platform is the only required decision, declared by extending `ZeroPlugin`; the plugin main class package is scanned by default | ADR-0016/ADR-0022; the seed stays historical |
| the entry scans a package and activates every slice eagerly | `scan` is optional, explicit `command`/`component`/`config` declarations are available, and unused slices are created on first use; `Zero.builder(JavaPlugin)` is the ordinary-plugin entry | ADR-0019; `ZeroPlugin` remains the full-lifecycle tier |
| the seed design limits events to components that implement `Listener` | `zero.listener(...)` adds scoped per-event listeners with filter, priority, deadline and instance-owned cleanup; component listeners are unchanged | the UltiTools temporary-listener gap; ADR-0020 |
| Folia entity/region affinity was a documented non-goal | `zero.executors()` exposes explicit global, async, region and entity contexts; Paper shims the Folia schedulers and Folia uses real region threads | ADR-0021; the `Scheduler` keeps its global/async surface |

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
| D14 | the single artifact needs a runtime platform choice without `ServiceLoader` or project package literals | `PaperPlatforms` probes the server's own Folia marker class; ADR-0014/ADR-0022 record it as the only probe |

No layer, slice, cyclic-dependency, `.internal` leakage, `Bukkit.*` or static-state violation was
found: `ArchitectureTest` and `SourceRulesTest` pass on the audited tree.

## 6. Per-release review

1. Re-run this audit and update §1–§5.
2. Review the API index statuses: a type public for two minors with documentation and tests is
   eligible for `provisional` per the design state machine; record the decision either way.
3. Confirm the nine ports are still accurate; a new port needs an ADR.
4. Re-check the published artifact: size, isolation and the flattened POM.
5. Re-check the Folia marker class after every Paper/Folia baseline change.
