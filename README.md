# UltiKits Zero

[![CI](https://github.com/UltiKits/Zero/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/UltiKits/Zero/actions/workflows/ci.yml)

A strictly layered, zero-dependency Paper plugin library: typed commands, configuration, messages,
items, data, UI, scheduling and diagnostics — without a plugin host, a module loader or a cloud
surface.

> **Status: `0.4.0` (M8 API and developer-experience gap closure).** The container, lifecycle, typed commands,
> YAML configuration, messages, rich items, the asynchronous JSON data store, UI menus and Paper dialogs
> are implemented and tested; `0.4.0` closes the deferred command, configuration, data, UI and runtime gaps
> against UltiTools. The surface is still experimental and may change until 1.0.

## Why another library

A small Paper plugin keeps writing the same boilerplate: parsing subcommands, binding config values,
colouring messages, mapping a table, building a menu. UltiTools already solves that, but only by
making the plugin depend on a *server framework*: a plugin on the server, a module system, a cloud
connection and five third-party runtime libraries.

UltiKits Zero takes the daily 20% and makes it a plain library. A consumer declares one coordinate
and constructs a `Zero` instance in `onEnable`; there is no `depend`, no `connect()`, no global
singleton and no network lifecycle.

## The five zeros

| Promise | Meaning | How it is checked |
| --- | --- | --- |
| **Zero declared runtime dependencies** | The published POM declares no third-party runtime dependency; Paper provides Adventure, Gson and SnakeYAML | Enforcer, `DependencyPolicyTest`, `PublishArtifactIT` |
| **Zero global state** | No `Zero.getInstance()`, no static registries; every plugin owns its `Zero` | `SourceRulesTest`, `ArchitectureRuleSelfTest` |
| **Zero companion plugin** | A plain JAR: no `plugin.yml`, no UltiTools, Vault or PlaceholderAPI requirement | `PublishArtifactIT` JAR scan, CI |
| **Zero runtime downloads** | The library never downloads; only Paper's library loader may resolve before `onEnable` | `SourceRulesTest`, rules `ARCH-Z16` |
| **Zero silent failure** | Declaration errors are aggregated before activation; runtime errors carry `ZERO-*` codes | Error catalog gate, `GOV-Z03` |

## What 0.4.0 ships

- **Four Maven modules, one published artifact.** `kernel` (no Paper on its classpath), `game`
  (plugin-author contracts), `platform` (the only layer allowed to call Bukkit), `distribution`
  (composition root, published as `com.ultikits:UltiKits-Zero`).
- **Compile-enforced layer direction.** `kernel` has no `paper-api`; `game` has no `platform`;
  `platform` has no `bootstrap`; Enforcer forbids the reverse edges.
- **Executable gates.** ArchUnit layer/slice rules, source scans for forbidden APIs and package
  names, POM scope policy, flattened-POM and shaded-JAR assertions, error-code and debt checks,
  Javadoc and coverage reports.
- **A real data slice.** `Zero.data(Class)` with `Entity<String>`/`Entity<Long>`, an asynchronous
  single-writer JSON store, indexes, ordering, paging, transactions and flush-on-close.
- **Paper dialogs and localized items.** `Notice`, `Confirm` and `Form` use Paper's Dialog API;
  items support a controlled data-component allowlist and plugin-scoped markers.
- **API completeness for the daily 20%.** Query operators and repository batch methods, `Items`
  stack codecs, click-aware menus with in-place updates, typed dialog inputs, per-recipient message
  rendering and an injectable locale resolver; 66 of the 100 public types allowed by ADR-0010.
- **Deferred-gap closure (`0.4.0`).** Command concurrency admission (`@UsageLimit`) and
  configuration-bound cooldowns, custom configuration converters and `ConfigModel.save()`,
  `Query.limit/offset` and `Op.LIKE`, a `PagedMenu` with flicker-free navigation, `Button.refresh`,
  `Menu.Builder.fill`, `Form.onCancel`, UI session inspection, `@PlayerCache` with quit cleanup and
  `Zero.reload()` returning a `ReloadReport`.
- **Remaining developer-experience gaps.** Per-recipient titles (`Messages.sendTitle`), catalog
  introspection (`Messages.has`), a configuration reload hook (`ConfigModel.onReload`), provider-bound
  schedules (`@Scheduled(periodKey)` + `ZeroBuilder.scheduleTicks`), raw item components
  (`ItemSpec.Builder.data`), positional menu buttons and borders, a form initial value and a
  transaction that returns a value (`DataStore.transactionReturning`).
- **Declaration and lifecycle completion.** Sender types now express player/console targets
  (`Player`, `ConsoleCommandSender`, `CommandSender`) and `@Sender` is optional; help and completion
  filter unreachable routes; synchronous command failures log `ZERO-1106` and reach the sender.
- **Developer-surface completion.** `Text.of(key, args...)` carries deferred arguments through item
  snapshots; configuration aggregates every field error and supports typed `List`/`Set` values;
  transactions can open new tables; menus accept a once-only `onClose` action; `ItemSpec.toBuilder`
  derives modified items; `ZeroPlugin` callbacks cannot leak a running instance.
- **Self-tested gates.** Every architecture and source rule is proven to fire on a fixture, so an
  empty repository cannot make the gates vacuously green.
- **CI and review templates.** `./mvnw -B -ntp clean verify` on JDK 25, a separate kernel lane,
  structure reports, PR checklist and issue forms.

## Roadmap

| Milestone | Scope |
| --- | --- |
| **M0** | Governance, 4-module skeleton, gates, CI — **done** |
| M1 | Kernel runtime, entry API, sample plugin — **done** |
| M2 | Command, configuration and text slices — **done** |
| M3 | Items and JSON data storage — **done in 0.1.0; hardened in 0.2.0** |
| M4 | Inventory UI, dialogs, scheduling and event scanning — **done in 0.2.0** |
| M5 | Relocation, `libraries`, benchmarks, docs, `0.1.0` release gate — **completed in 0.2.0** |
| M6 | Data/UI hardening, real-server and release gates, `0.2.0` — **done** |
| M7 | API/developer-experience completion and the `0.3.0` release — **done** |
| **M8** (current) | Deferred-gap closure, UI/data ergonomics and the `0.4.0` release — **done** |

## Build from source

Requirements: **JDK 25** and network access for the first wrapper download. No global Maven is
needed; the repository pins Maven 3.9.11 through the wrapper.

```bash
export JAVA_HOME=/path/to/jdk-25          # Windows: set JAVA_HOME=...
./mvnw -B -ntp clean verify               # all gates
./mvnw -B -ntp -pl ultikits-zero-kernel test
./mvnw -B -ntp -pl ultikits-zero-distribution -am package
./mvnw spotless:apply                     # apply google-java-format
```

`verify` prints the structure report to `ultikits-zero-distribution/target/structure-report.md` and
`structure-report.json`. The shaded artifact is
`ultikits-zero-distribution/target/UltiKits-Zero-0.4.0.jar`.

Builds must run on JDK 25: the Enforcer rejects other JVMs with a clear message, because the format
gate and the Paper baseline are pinned together.

## Repository layout

| Path | Purpose |
| --- | --- |
| `ultikits-zero-kernel` | Platform-free contracts and mechanisms |
| `ultikits-zero-game` | Plugin-author contracts; controlled Paper types in signatures |
| `ultikits-zero-platform` | Paper/file-system adapters; the only layer that calls Bukkit |
| `ultikits-zero-distribution` | Composition root, shaded artifact, architecture gates |
| `docs/ultikits-zero-design.md` | The seed design document (Chinese, authoritative for intent) |
| `docs/adr/` | Architecture decision records |
| `docs/architecture/` | Owners, rule status, debt ledger |
| `PROJECT.md` | Repository invariants and workflow for contributors and coding agents |

## Integration

Choose **exactly one** access mode; mixing them makes the classpath ambiguous.

Shade into the plugin:

```xml
<dependency>
  <groupId>com.ultikits</groupId>
  <artifactId>UltiKits-Zero</artifactId>
  <version>0.4.0</version>
</dependency>
```

Let Paper resolve it before `onEnable`:

```yaml
name: MyPlugin
main: com.example.myplugin.MyPlugin
version: '1.0.0'
api-version: '1.21'
libraries:
  - com.ultikits:UltiKits-Zero:0.4.0
```

`paper-plugin.yml` supports the same idea through a `PluginLoader`; see the design document §2.4.
The shaded and `libraries` samples under `examples/` are built by CI. The real-server smoke script
(`scripts/paper-smoke.sh`) is wired to a configurable Paper download; it is skipped when the CI
secret is absent. Paper 26.3, Adventure 5.2.0, Java 25 and Minecraft API 1.21 are the only supported
platform; Spigot and Folia are explicit non-goals.

## Governance

- [Quick start](docs/quickstart.md) — install, first plugin, and one page per slice.
- [Cookbook](docs/cookbook.md) — pagination, item persistence, transactions and locale recipes.
- [Migration from UltiTools](docs/migration/ultitools.md) — the compiling mapping table.
- [Design document](docs/ultikits-zero-design.md) — scope, layers, slices, rules, milestones.
- [PROJECT.md](PROJECT.md) — invariants, build and review workflow.
- [COMPATIBILITY.md](COMPATIBILITY.md) — what is promised, and what is not.
- [ADR index](docs/adr/README.md) — the structural decisions the project rests on.
- [Rules](docs/architecture/rules.md) — every rule, its checker and its current status.
- [UltiTools gap audit](docs/architecture/ultitools-gap-audit.md) — what was compared, closed and deliberately deferred.
- [Error codes](docs/error-codes/README.md) — code segments and logging format.

## License

MIT © 2026 UltiKits.
