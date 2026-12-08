# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/). `0.x` is experimental; see `COMPATIBILITY.md`.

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
