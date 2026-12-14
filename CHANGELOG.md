# Changelog

This log follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
The [compatibility policy](COMPATIBILITY.md) describes the experimental 0.x API.
See [release notes](website/content/docs/en/development/releases/index.md) for upgrade steps.

## Unreleased

### Added

- `Zero.listener(Class)`: builds a temporary listener for one Bukkit event, with `filter`,
  `priority`, `ignoreCancelled`, `expiresAfter(Ticks)`, `eventHandler` and a `listen(...)`
  shortcut. The handler returns `true` to unregister after the event; the same handle can be
  registered again after removal.
- `api.runtime.listener.ZeroListener` and `api.runtime.spi.ListenerRegistrar`: the handle/contract
  and the new platform registration port. The owning `Zero` instance tracks every temporary
  listener and unregisters what is still registered when it closes.
- `Platform.listenerRegistrar()`: the ninth platform port, implemented by the Paper and Folia
  platforms with one marker listener per registration. A custom platform must implement it.
- `Zero.executors()`: an `ExecutionService` with explicit `global()`, `async()`, `region(...)` and
  `entity(...)` contexts. `Executor.execute` always queues on the target context, `executeLater`
  adds a tick delay and `submit(Supplier)` returns a non-blocking `Execution`; `then`, `thenOn` and
  `onError` keep callback contexts explicit. Region work uses the Paper-provided Folia
  `RegionScheduler`/`EntityScheduler` on both Paper and Folia.
- `Handle#execute(Runnable)`: resolves a player or entity handle on the global thread and queues the
  action on the owning entity context.
- `ZERO-5006` for a region world that is no longer loaded and for execution supplier/callback
  failures; close-after-use keeps `ZERO-5002`.
- Two controlled platform types, `org.bukkit.event.Event` and `org.bukkit.event.EventPriority`,
  enter the signature allowlist (ADR-0020). ADR-0021 adds no platform types. The public surface is
  95 of the 100 allowed types.
- ADR-0020 and ADR-0021, a temporary-listener section and an execution-context section in the
  compatibility policy, the scheduling, threading and Folia guides, the API reference, cookbook
  recipes, the UltiTools migration table and `0.9.0` addition notes.

### Changed

- **One Paper-family artifact.** The `folia` module merges into `paper`; `UltiKits-Zero` and
  `UltiKits-Zero-Folia` are gone and `UltiKits-Zero-Paper` serves both servers with runtime backend
  detection. `ZeroPlugin` moves to `com.ultikits.zero.platform.paper` and declares its own platform;
  `PaperPlatform`/`FoliaPlatform` become factory classes and `UniversalPlatform` is removed
  (ADR-0022). The repository gates move to the non-published `qa` module.
- A temporary listener registers on the global thread only (`ZERO-5001`) and refuses use after
  `Zero.close()` (`ZERO-5002`). A filter or handler that throws is logged and ignored; the
  registration is kept and other listeners still run.
- `Platform#execution()` is a required factory; the shipped Paper and Folia platforms return the
  shared `BukkitExecutionService`. `Scheduler` keeps its global/async behaviour unchanged.
- Region and entity affinity is explicit. `global()` is the Paper main thread or the Folia global
  region thread and does not own arbitrary regions; `region(location)` is fixed to its chunk;
  `entity(entity)` follows teleports and retires on removal. There is no `main()` alias, no blocking
  `join()`, no inline execution when `isCurrent()` is true and no automatic ownership inference.
- `ZeroRuntime` creates the execution service on first use and registers it as an injectable
  supplier; `Zero.close()` cancels its tasks through the platform.

### Documentation

- Added a runnable HelloZero tutorial, a [project exporter](scripts/quickstart.py) and a CI
  check that builds the shaded example from the tutorial.
- Reorganized the English and Chinese entry points, guides, API reference, cookbook, migration
  steps and [first-run troubleshooting](website/content/docs/en/%28documentation%29/getting-started/troubleshooting.md).
- Clarified thread ownership, lazy initialization, reload failures and JSON persistence in
  the reference and Javadoc. The site checks internal anchors and API catalog coverage.

## [0.8.0] - 2026-12-10

The progressive adoption release: an ordinary `JavaPlugin` can start with one declaration, expand to
a package scan and later switch to `ZeroPlugin` without rewriting the plugin. Activation is opt-in
per declaration and lazy per slice. This is an additive release; no public type or method was removed
or changed.

### Added

- `Zero.builder(JavaPlugin)`: resolves the `PlatformFactory` the plugin implements, so an ordinary
  `JavaPlugin implements UniversalPlatform/PaperPlatform/FoliaPlatform` can use
  `Zero.builder(this).command(...).enable()` without passing a `Platform`. The two-argument overload
  remains for custom platforms and test doubles.
- `ZeroBuilder.command(Class)`, `component(Class)` and `config(Class<? extends ConfigModel>)`: one
  explicit declaration each, without a JAR scan. The class is validated, constructed by the
  container, injected and closed exactly like a scanned class. Explicit and scanned declarations are
  merged by class name, so adding `scan(...)` later installs each class once.
- Lazy slice activation: `messages`, `itemRenderer`, `selection`, `ui`, `dataStore` and the root
  signal scope are created on first use or first component injection. A messages-only plugin no
  longer opens the data store or registers a UI listener; a signals-only plugin does not load the
  catalog, data or UI.
- `Container.registerSupplier(Class, Supplier)`: the composition root registers lazy external beans;
  the supplier is evaluated once, on the first injection point that requests it. The kernel test lane
  covers evaluation-on-demand, null/type failures and unresolved suppliers.
- `Zero.config(T)` binds an undiscovered `@ConfigFile` model on demand and adds it to
  `Zero.reload()`.
- `ProgressiveAdoptionTest` (MockBukkit) and `examples/zero-plain`: the plain-`JavaPlugin` entry, the
  per-slice counters, explicit declarations, dedupe, on-demand config, off-thread first use and
  rollback of a partially created service graph.
- ADR-0019 (progressive adoption); the docs page "Adopt it incrementally"; the plain-`JavaPlugin`
  sample in the cookbook. The public-type budget stays at 90 of the 100 allowed types.

### Changed

- `ZeroBuilder.scan(...)` is optional. `enable()` with no scan and no declaration is valid and starts
  an idle instance; the `IllegalStateException("...scan(packagePrefix) is required")` error is gone.
- `Platform` factory timing: `runtime()`/`scheduler()` are still called while the runtime is
  constructed; the other factories are called when the composition root first needs the port. UI,
  data and on-demand configuration creation happen on the global thread.
- `ZeroRuntime` is split into `ZeroDeclarations`, `ZeroServices` and the orchestration root so the
  600-line source budget stays green; the close order (ledger, components, signals, data, platform)
  is unchanged.
- The first call that creates the UI or the data store must run on the global thread (`ZERO-5001`);
  `messages()`, `items()`, `selection()` and `signals()` may initialize on the caller's thread. Once
  close starts, a not-yet-created closeable service fails with `ZERO-5002` instead of leaking.
- `docs/error-codes/README.md`, `COMPATIBILITY.md` §2.7, `docs/quickstart.md`, the site pages and the
  ADR index describe the progressive path; `ZeroPlugin` behaviour is unchanged.

### Removed

- The `ZeroBuilder.enable()` precondition that required at least one `scan(...)` prefix. No API was
  removed; existing `Zero.builder(plugin, platform).scan(...)` call sites are unchanged.

## [0.7.0] - 2026-12-10

The reactive state release: a scope-owned signal graph sits on top of the container and fills the
state gap the container deliberately leaves open. Existing slice behaviour is unchanged; this is an
additive API release.

### Added

- The signal API (`com.ultikits.zero.api.runtime.signal`): `SignalScope`, `Signal`,
  `ReadOnlySignal`, `Ref`, `Subscription`, `AsyncSignal` and `AsyncValue`. The root scope is
  created by the composition root, obtained from `Zero.signals()` and injected into components.
- Writable state with configurable equality, lazy memoized `computed` values, dependency tracking,
  `effect` subscriptions with cleanups, `batch` coalescing and child scopes through `fork()`. A
  child scope may derive from an ancestor signal, which keeps per-player state concise; a dependency on a sibling,
  descendant or unrelated graph is rejected with `ZERO-4201`.
- `AsyncSignal` with `AsyncValue.Loading`/`Data`/`Error`: the loader runs on the scheduler's
  asynchronous lane, the result is delivered on the global thread, and `refresh()` supersedes an
  in-flight load while keeping the previous value.
- `SignalScope` is `AutoCloseable` and can be used in try-with-resources; `closeWithFailures()`
  returns the cleanup list while `close()` reports each failure with `ZERO-4207`. Child scopes can
  be named with `fork("cart")`, and failure messages carry the scope path.
- `ConfigModel.onBound()` runs once after the initial bind with the file values installed, so a
  configuration-driven signal is correct at activation; `onReload()` keeps its reload semantics.
- `@PlayerCache` closes removed map values or keys that implement `AutoCloseable`, so a
  `Map<UUID, SignalScope>` (or a map of `AutoCloseable` session records) releases per-player scopes
  without a hand-written quit listener; a failing close logs `ZERO-4105`.
- Disposal ordering for scopes: children first, then nodes in reverse creation order, then close
  callbacks; `Zero.close()` disposes the root scope after the container's `@PreDestroy` callbacks.
- Error codes `ZERO-4201`–`ZERO-4207` for invalid dependencies, off-thread access, use after
  disposal, illegal operations, effect and cleanup failures, unsettled updates and disposal
  failures; the catalog gains the `42xx` reactive-state sub-segment.
- ADR-0018 (signal API); the public-type budget moves from 83 to 90 of the 100 allowed types.

### Changed

- The composition root registers `SignalScope` as a component singleton, so `@Autowired`
  constructors receive the root scope like any other service.
- `docs/quickstart.md`, `docs/cookbook.md`, `COMPATIBILITY.md` and the example plugin document and
  exercise the new API.

No public type or method was removed or changed in `0.7.0`.

## [0.6.0] - 2026-12-09

The entry and selection release: a plugin class declares its platform by implementing the
artifact's entry interface, the convenience base class scans the plugin main class package by
default, and `zero.selection()` exposes live player, entity and chunk queries. This is a breaking
entry change plus a new runtime API; existing slice behaviour is unchanged.

### Added

- `PlatformFactory` (`com.ultikits.zero.api.entry`): a plugin-carried factory that `ZeroPlugin`
  resolves, so a plugin class can declare `implements UniversalPlatform` instead of overriding
  `platform()`.
- The selection API (`com.ultikits.zero.api.runtime.selection`): `SelectionService`,
  `Selection`/`LiveSelection`/`SnapshotSelection`/`SingleSelection`,
  `PlayerHandle`/`EntityHandle`/`ReadOnlyProperty`/`NumericProperty`, with deterministic ordering and
  live/snapshot semantics; obtained from `Zero.selection()` or by injection, with
  `Platform#selection()` supplying the platform implementation. Off-thread live access fails with
  `ZERO-5005`.
- `UniversalPlatform`, `PaperPlatform` and `FoliaPlatform` are now plugin entry interfaces with a
  default `create()`; `PaperPlatform.create(JavaPlugin, RuntimeBackend)` replaces the two-argument
  constructor for integrators.
- ADR-0015 (platform entry interfaces) and ADR-0016 (`ZeroPlugin` default scan); the public-type
  budget moves from 72 to 73.
- ADR-0017 (selection API): `org.bukkit.entity.EntityType` and `org.bukkit.Chunk` join the controlled
  platform types; the public-type budget moves from 73 to 83.

### Changed

- `ZeroPlugin` scans the plugin main class package for `@Component`, `@Command` and `@ConfigFile`
  by default; `configure(ZeroBuilder)` is now optional and additive, and the catalog/data/locale
  defaults are unchanged.
- `ZeroPlugin.platform()` is a concrete method that resolves the implemented entry interface; a
  subclass that implements neither an entry nor an override fails `onEnable` with a clear
  `IllegalStateException` instead of a compile error.
- `Platform` gains `selection()`; a custom platform implementation must implement it, and the three
  published platforms already do.
- Quickstart, README, migration guide, compatibility/deprecation ledgers and the example plugins use
  the `implements XxxPlatform` shape.

### Removed

- The public `PaperPlatform(JavaPlugin)` / `PaperPlatform(JavaPlugin, RuntimeBackend)` and
  `FoliaPlatform(JavaPlugin)` constructors; use the entry interface or its static factories.

## [0.5.0] - 2026-12-09

The multi-platform architecture release: ten modules, three artifacts, an explicit `Platform` SPI
and Paper + Folia support. Runtime behaviour of the slices is unchanged; this is a structural
breaking change.

### Added

- `Platform` composition SPI (`com.ultikits.zero.api.entry`) plus the `CommandInstaller` and
  `ConfigBinder` ports; `ZeroRuntime` obtains every adapter through it.
- `Zero.builder(JavaPlugin, Platform)` and `ZeroPlugin.platform()`; Paper, Folia and universal
  platform entries (`PaperPlatform`, `FoliaPlatform`, `UniversalPlatform.create`).
- `UiBackend.shutdown()` default method so the composition root no longer needs a concrete UI
  implementation.
- `UltiKits-Zero-Paper` and `UltiKits-Zero-Folia` coordinates; the universal `UltiKits-Zero` now
  detects Folia at runtime and selects the matching platform.
- Folia runtime backend using `GlobalRegionScheduler`, `AsyncScheduler` and `isGlobalTickThread`.
- Package split: `game.*` → `api.*`, `platform.data.*` → `data.*`, Bukkit adapters under
  `com.ultikits.zero.bukkit.*`, Paper/Folia under `com.ultikits.zero.platform.{paper,folia}.*`.
- ADR-0013 (ten modules, three artifacts, package renames) and ADR-0014 (`Platform` SPI and
  explicit injection); `ARCH-Z22` raises the rule budget to 27.
- Aggregate JaCoCo coverage gate, platform isolation artifact ITs, Folia MockBukkit lane and a
  Folia smoke script.
- `docs/releases/0.5.0.md`.

### Changed

- `bootstrap` is a standalone module whose compile classpath contains only `kernel`, `api` and the
  provided server API; it never imports `data`, `bukkit`, `paper` or `folia`.
- `distribution/` groups the three published artifacts and shares shade/flatten/failsafe
  configuration through a `pom` aggregator.
- The API index allows the three platform entry packages and records them as
  `layer=platform, slice=entry`; other public platform types still fail.
- `data` is platform independent; it no longer lives under `platform`.

### Removed

- `Zero.builder(JavaPlugin)` and the four-module topology (`ultikits-zero-kernel`,
  `ultikits-zero-game`, `ultikits-zero-platform`, `ultikits-zero-distribution`).
- `platform.data.json.internal` and the Paper-prefixed adapter class names.

### Fixed

- Composition-root listener registration for `@PlayerCache` now goes through the platform port
  instead of importing a Paper adapter.
- Coverage is measured once over the whole reactor instead of per module, so code tested by the
  universal artifact is no longer reported as uncovered in its own module.

## [0.4.0] - 2026-12-08

The deferred-gap release: command execution policies, writable and extensible configuration, query
windows and fuzzy matching, paginated and refreshable menus, player caches and a global reload.

### Added

- `@UsageLimit(SENDER/ALL)`: refuses a concurrent invocation of the same route non-blockingly,
  sends `command.busy`, and releases the lock when the route returns, throws or its asynchronous
  task completes. A busy refusal does not consume the cooldown.
- `@Cooldown(key = "...")` with `ZeroBuilder.cooldown(String, IntSupplier)`: the value is resolved on
  every invocation, so a configuration reload applies immediately; zero or less disables the
  cooldown and a throwing provider is reported as `ZERO-1106`.
- `ConfigConverter<T>` and `ZeroBuilder.converter(...)` for application-specific configuration
  types, including `List<T>`/`Set<T>` elements; `Material`, `NamespacedKey` and `World` are built-in.
- `ConfigModel.save()`: validates first, replaces existing values in place with comments preserved,
  appends missing keys, keeps unknown keys and writes atomically (`ZERO-2103` on failure).
- `Query.limit(int)`, `Query.offset(int)` and `Query.Op.LIKE`; `count(Query)` ignores the window,
  `page` pages inside it and `deleteAll(Query)` respects it.
- `PagedMenu<T>` with a reserved navigation row, clamped pages and in-place page updates;
  `Button.refresh(...)`, `Menu.Builder.fill(...)`, `Form.Builder.onCancel(...)` and
  `UiService.isOpen/current`.
- `@PlayerCache` for `Map<UUID, ?>`, `Set<UUID>` and `Map<?, UUID>` fields: entries are removed on
  `PlayerQuitEvent`; an invalid shape fails activation with `ZERO-4104`.
- `Zero.reload()` returning `game.runtime.ReloadReport`: reloads the catalog and every bound
  configuration model, aggregates per-model failures and requires the server thread (`ZERO-5001`).
- `Messages.send/render/sendActionBar` overloads that accept a catalog path string.
- `ItemSpec.Builder.addLore(Text...)`.
- `Messages.sendTitle(...)`: title and subtitle rendered per recipient in that recipient's locale,
  with default (0.5 s / 3 s / 1 s) or explicit fade times; `Messages.has(MessageKey)`/`has(String)`
  report whether a catalog path exists in any loaded locale.
- `ConfigModel.onReload()`: a protected hook that runs after every successful reload (direct or
  through `Zero.reload()`), for invalidating derived state; it does not run on activation.
- Config-bound scheduling: `@Scheduled(periodKey = "...", delayKey = "...")` resolved through
  `ZeroBuilder.scheduleTicks(String, ToIntFunction<Zero>)`. The provider receives the running
  instance, so it can read a bound configuration. Unknown keys, non-positive periods and throwing
  providers fail activation with `ZERO-4103`.
- Raw item components: `ItemSpec.Builder.data(DataComponentType.Valued, T)` accepts any valued
  component and `data(DataComponentType.NonValued)` any flag, including components outside the
  controlled allowlist. They are applied to the rendered stack and deliberately stay out of the JSON
  snapshot.
- `Menu.Builder.button(row, column, ...)` places a button by position and `fillBorder(ItemSpec)` fills
  only the outer ring; an explicit button always wins.
- `Form.TextField.initial` and `Form.Builder.text(..., initial)` pre-fill a dialog text input; the
  three-argument constructor stays source-compatible.
- `DataStore.transactionReturning(Function)`: a transaction that returns the callback's value. It is a
  separate method because an overload would make `tx -> repository.save(row)` ambiguous.

### Changed

- `Scheduler.sync` returns `TaskHandle` instead of `void`; existing call sites compile unchanged.
- `@Cooldown.value()` defaults to `0`; a declaration without a positive value or a key is rejected
  instead of silently disabling the cooldown.
- A `Form` cancel button now runs `onCancel`; a blank required field still re-prompts.
- The public surface is 66 of the 100 types allowed by ADR-0010; ADR-0011 records the additions. The
  follow-up pass adds methods only, so the type count is unchanged.
- `@Scheduled.period` is no longer required: a method declares exactly one of `period` or
  `periodKey`, and an invalid declaration now fails activation instead of never being scheduled.
- `Zero.reload()` now re-resolves key-bound `@Scheduled` methods after the configurations reload and
  restarts them with a fresh phase; a failing provider keeps the previous schedule and is reported.

### Fixed

- Pagination no longer relies on the unchecked `entries.get(page * size + slot)` recipe: `PagedMenu`
  clamps pages and renders navigation with refreshing buttons.
- `Button.refresh` actions can update the open inventory without a close/open cycle.
- Architecture governance: the rule budget is 26 with an owner per rule (ADR-0012); the empty
  `kernel.data.spi`, `game.command.spi`, `platform.paper.internal` and `platform.data.internal`
  placeholder packages are deleted; `docs/architecture/current-tree.md` records the shipped package
  and port inventory; `COMPATIBILITY.md` no longer calls the surface "provisional" while the API
  index says "experimental"; `PROJECT.md` states the cross-slice rule the build enforces; the release
  note and benchmark artifact names match `pom.xml`.

### Known limits

- JDBC/MySQL, Grid/declarative GUI, the Brigadier backend, an independent testkit artifact,
  config-bound `@Scheduled`, `saveBeforeRemove` and AOP transactions remain deferred or non-goals;
  see `docs/architecture/ultitools-gap-audit.md`.
- `Zero.reload()` is best effort: it reschedules key-bound `@Scheduled` methods but does not rebuild
  components, and literal-timed tasks keep running with their original timing.

## [0.3.0] - 2026-12-08

### Added

- Command sender inference: a `Player`, `ConsoleCommandSender` or other `CommandSender` subtype
  parameter is the sender unless it carries `@Arg`; `@Sender` is optional. Help and tab completion
  hide routes the current sender cannot use by permission, OP status or sender type.
- Explicit `help` routes take precedence over generated help.
- `Text.of(key, args...)`, `Text.parsed(template, args...)` and `Text.arguments()` keep named
  arguments with the value; `Messages.render(text, locale, args...)` renders in an explicit locale.
  Arguments survive item snapshots and the default item renderer applies template arguments.
- Configuration validates every field before activation and reports all conversion/constraint
  errors together with `file:path` locations; `List<T>`/`Set<T>` of supported scalar types are
  supported, and decimal `@Range` values are no longer truncated.
- `Repository.findFirst(Query)`, `Repository.exists(Query)` and `Query.orderByDesc(column)`.
- Data transactions can open a table for the first time through `zero.data(...)`; the table joins
  the transaction snapshot and commits or rolls back with it.
- `Menu.Builder.onClose(Consumer<Player>)` for once-per-session cleanup; it is not fired by an
  in-place `UiService.update` or plugin shutdown.
- `ItemSpec.toBuilder()` for deriving a modified spec without rebuilding it.
- An UltiTools API/developer-experience audit with the closed and deliberately deferred gaps:
  `docs/architecture/ultitools-gap-audit.md`.

### Changed

- New public methods are `@since 0.3.0`; the surface remains 61 top-level types (no new type,
  module, dependency or error code).
- Synchronous command body failures are logged with `ZERO-1106` and still send the
  `command.error` receipt to the sender.
- `ZeroBuilder` rejects duplicate argument parsers and suggestion keys instead of silently
  overwriting the earlier registration.

### Fixed

- `ZeroPlugin` closes its running instance when `onZeroEnabled` or `onZeroDisabled` throws, instead
  of leaking listeners, tasks or the data lock.
- Configuration validation no longer mutates the model or writes missing keys when any field fails.

## [0.2.0] - 2026-12-08

### Changed (breaking)

- `Button.action()` is replaced by `Button.click(Player, ClickKind)`; use `Button.of(icon,
  BiConsumer<Player, ClickKind>)` when the action needs the click kind.
- `Form.Builder.field(...)` is renamed to `Form.Builder.text(...)`; `Form.Field` is now a sealed
  hierarchy (`TextField`, `ToggleField`, `NumberField`, `ChoiceField`) and gains toggle/number/choice
  inputs. The answer map stays `Map<String, String>`.
- `Query.Condition` carries a `Query.Op`; `Query.where/and(column, value)` remain equality.
- `Messages.send` renders once per recipient, so a forwarding audience (for example the server) is
  localized per player instead of once with the fallback locale.
- Moved the data contracts from `com.ultikits.zero.game.data` to
  `com.ultikits.zero.kernel.data`; the JSON backend now lives in
  `com.ultikits.zero.platform.data.json.internal`.
- `Entity` is generic: `Entity<String>` for UUID identifiers and `Entity<Long>` for JSON
  auto-increment identifiers. `Repository` and every repository lookup carry the identifier type.
- `Zero.data(Class)` replaces the standalone `DataStore` constructor; the composition root opens,
  flushes and closes the store.
- `ItemMarker` gains plugin-scoped keys via `ItemMarker.forPlugin`; the static methods remain as the
  shared default. Item data components are limited to an explicit allowlist.

### Added

- `Zero.config(Class)` for bound configuration models and `Zero.dataStore()` plus
  `DataStore.transaction(Consumer)` for multi-table transactions and explicit flushes.
- Query operators `ne`, `gt`, `gte`, `lt`, `lte` and `in`, repository `exists`, `saveAll`,
  `deleteAll(Query)` and `deleteAll()`.
- `UUID` and `Duration` configuration fields, with compact missing-key write-back; missing siblings
  under one parent are merged into a single YAML block.
- `Items.encode`/`encodeAll`/`decode`/`decodeAll`/`isEncoded`: Base64 of Paper's versioned NBT item
  bytes for persistence.
- `ClickKind`, click-aware buttons and `UiService.update` for in-place menu re-rendering; typed form
  inputs (toggle, number range, single choice).
- `LocaleResolver` (injectable through `ZeroBuilder.localeResolver`), `Messages.forEachRecipient`
  and `Messages.sendActionBar`.
- `@Subcommand(requireOp)` and `Ticks.of(Duration)`/`Ticks.toDuration()`.
- ADR-0010 raises the public-type budget to 100; the surface is 61 types.
- Paper Dialog rendering for `Notice`, `Confirm` and `Form`; chest menus remain for `Menu`.
- Locale-aware item rendering through `ItemRenderer` and `Messages`; catalog keys no longer leak as
  `namespace:path` in menus, buttons, notices, confirmations or forms.
- Asynchronous single-writer JSON persistence with `fsync`, atomic rename, flush-on-close, legacy
  array migration, map-backed equality indexes, ordering, paged queries and transaction rollback of
  field values.
- Data-store directory locking (`ZERO-3106`) and explicit data lifecycle in `Zero`.
- Command framework replies and help text use catalog keys with English fallbacks.
- Scheduler-owned public tasks are cancelled on `close()`; new work is rejected with `ZERO-5002`.
- Config files accept flat dotted keys and reject nested/flat duplicates (`ZERO-2101`).
- Maven Central publishing profile, GPG/sources/Javadoc artifacts and a version-agnostic release
  workflow.
- `YamlConfigBinderTest`, `PaperUiBackendTest`, component/marker item tests and data-store coverage.

### Fixed

- A command with `@Cooldown` no longer consumes the cooldown when its arguments cannot be parsed:
  the cooldown is stamped only after the arguments bind.
- Missing configuration keys that share a parent are written as one merged YAML block instead of two
  duplicate top-level keys that would fail the next reload.
- Corrupt data files now quarantine and start empty as documented instead of aborting activation.
- Unknown data columns survive a rewrite; data transactions restore field values.
- Two UI backends in one classloader dispatch a chest click exactly once.
- Config flat dotted keys are no longer silently ignored.

### Notes

- The public API is still provisional (61 top-level types of the 100 allowed by ADR-0010);
  this release is `0.2.0`.
- The design seed's appendix B is superseded by `docs/migration/ultitools.md`.

## [0.1.0] - 2026-12-08

### Added

- Four-module Maven reactor (`kernel`, `game`, `platform`, `distribution`) with compile-enforced
  layer direction and a single published coordinate, `com.ultikits:UltiKits-Zero`.
- Maven Wrapper 3.3.4 pinned to Maven 3.9.11; builds require JDK 25.
- Spotless (google-java-format 1.32.0, AOSP style) and Maven Enforcer gates.
- ArchUnit layer/slice/cycle/internal-leak/kernel-purity/Bukkit-access rules with violation
  fixtures that prove every rule fires.
- Source-rule gate for banned packages, package-name literals, relative resources, `ServiceLoader`,
  static mutable state, `ThreadLocal`, bare threads/executors, `System.out/err`, `printStackTrace`,
  `setAccessible`, process/network APIs, oversized files and `Bukkit.*` outside platform/bootstrap.
- POM policy, flattened-POM and shaded-JAR gates; structure report generation.
- Generated public API index (`compatibility/api-index.json`) with a 60-type budget, Javadoc `@since`
  requirement and a committed-index consistency gate.
- Contract `package-info.java` files for all kernel and game slices, plus the platform adapter tree.
- Governance documents: design seed, five ADRs, owners, rule status, debt ledger, error-code catalog,
  README (English and Chinese), PROJECT, COMPATIBILITY and CONTRIBUTING.
- GitHub Actions CI (JDK 25 `verify` plus an isolated kernel lane), PR checklist and issue forms.

### Added (M1)

- Kernel runtime: `@Component`/`@Service`/`@Autowired`/`@Name`/`@Priority`/`@PostConstruct`/
  `@PreDestroy`/`@Scheduled`, a constructor-first container, component scanning, a registration
  ledger, aggregated diagnostics, `ZeroException` and the stable `ZERO-*` error codes.
- `Zero`, `ZeroBuilder` and `ZeroPlugin`; the composition root wires the Paper runtime backend,
  scheduler, text backend, listener registration, scheduled tasks and reverse-order close.
- Text slice: `Text`, `Arg`, `MessageKey`, `TextBackend`, `Messages`; YAML catalogs with locale
  fallback, MiniMessage rendering, unparsed placeholders and missing-key fallback.
- Scheduling: `Ticks`, `Scheduler`, Paper task handles, async/sync scheduling and `@Scheduled`.
- Platform adapters for runtime, scheduling and text; MockBukkit end-to-end activation test.
- Generated public API index (`compatibility/api-index.json`) with a 60-type budget and Javadoc gate.

### Added (M2)

- Typed commands: `@Command`, `@Subcommand`, `@Arg`, `@Sender`, `@Cooldown`, `@Async`, route
  matching, optional/greedy arguments, built-in parsers, custom `ArgumentType`s, tab completion,
  `SuggestionProvider`s and Paper command-map registration with rollback.
- Command validation before registration: duplicate roots/routes, non-public methods, unknown
  types, invalid greedy/optional ordering and unknown suggestion keys are aggregated.
- YAML configuration: `@ConfigFile`, `@Entry`, `@Range`, `@Pattern`, `@Size`, `@NotEmpty`,
  `ConfigModel`, nested paths, locale-independent values, comment-preserving generation of missing
  keys, atomic writes and reload-with-old-snapshot-on-invalid.
- A standalone `examples/zero-demo` plugin compiled against the published artifact, with CI coverage.

### Added (M3)

- Rich items: immutable `ItemSpec` builders, MiniMessage names and lore, glow, custom model data,
  stable PDC markers and a JSON snapshot; `Items.render`/`Items.read` round-trip and `ItemRenderer`.
- Data: `DataStore`, typed `Repository`, `@Table`/`@Column`, unique/key validation, equality
  `Query`, `Page`, atomic JSON files, corrupt-file quarantine and single-threaded transactions.
- Item and data integration tests, including MockBukkit item round-trips and restart/rollback
  persistence.

### Added (M4)

- UI contracts: `Menu`, `Button`, `Notice`, `Confirm`, `Form`, `UiService` and `UiBackend`, with
  chest menus, clickable buttons, confirmations, chat notices and chat-driven multi-field forms.
- Paper UI backend with inventory-holder isolation, click cancellation, quit cleanup and a
  single listener registered through the runtime port; `Zero.ui()` exposes the facade.
- MockBukkit integration tests for menu clicks, confirmation callbacks, notice delivery and form
  submission through an asynchronous chat event.

### Added (M5)

- API index frozen at 59 of 60 top-level types, with `@since` and Javadoc on every entry.
- Aggregated Javadoc (`doclint` excluding missing tags), a per-module JaCoCo line-coverage threshold
  of 25%, and a relocation/libraries integration test that forbids third-party classes in the shaded
  JAR.
- Standalone JMH benchmark suite and the published smoke baseline in `docs/benchmarks.md`.
- Version `0.1.0`, `docs/releases/0.1.0.md`, a tag-driven GitHub release workflow and a CI job that
  compiles the benchmark suite and the standalone sample.

### Notes

- The public surface is provisional until 1.0. `0.x` versions may break; see `COMPATIBILITY.md`.
- MockBukkit runs the server contract tests; a real Paper server smoke test remains future work.
- The empty-skeleton ArchUnit override `DEBT-Z001` was closed in `0.2.0`.
