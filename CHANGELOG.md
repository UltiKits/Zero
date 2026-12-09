# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/). `0.x` is experimental; see `COMPATIBILITY.md`.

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
- `distributions/` groups the three published artifacts and shares shade/flatten/failsafe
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
