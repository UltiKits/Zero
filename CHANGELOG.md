# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/). `0.x` is experimental; see `COMPATIBILITY.md`.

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

### Added (M1 in progress)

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
- The empty-skeleton ArchUnit override is recorded as `DEBT-Z001` and expires at `0.2.0`.
