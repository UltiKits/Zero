# UltiKits Zero

[![CI](https://github.com/UltiKits/Zero/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/UltiKits/Zero/actions/workflows/ci.yml)

A strictly layered, zero-dependency Paper and Folia plugin library: typed commands, configuration,
messages, items, data, UI, scheduling and diagnostics — without a plugin host, a module loader or a
cloud surface.

> **Status: `0.5.0` (multi-platform architecture release).** Ten modules, three published artifacts
> and an explicit `Platform` SPI: the same source runs on Paper and Folia, and the platform-specific
> builds contain only their own adapters. The container, typed commands, YAML configuration, messages,
> rich items, the asynchronous JSON data store, UI menus and dialogs are implemented and tested. The
> surface is still experimental and may change until 1.0.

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

## What 0.5.0 ships

- **Ten Maven modules, three published artifacts.** `kernel` (no Paper on its classpath), `api`
  (plugin-author contracts and ports), `data` (platform-independent JSON store), `bukkit` (shared
  Bukkit adapters), `paper` (registry-backed dialogs and the Paper entry), `folia` (regionized
  scheduling), `bootstrap` (entry points and the composition root), and three distributions under
  `distributions/`: `UltiKits-Zero` (universal), `UltiKits-Zero-Paper`, `UltiKits-Zero-Folia`.
- **Compile-enforced layer direction.** `kernel` has no `paper-api`; `api` has no platform
  implementation; `data` has no Bukkit; `bootstrap` has no implementation module; Enforcer forbids
  the reverse edges and `ARCH-Z22` proves the composition root stays abstract.
- **Explicit platform injection.** `Zero.builder(plugin, platform)` and
  `ZeroPlugin.platform()`; Paper/Folia/universal entries are `PaperPlatform`, `FoliaPlatform` and
  `UniversalPlatform.create(plugin)`. The composition root never guesses or reflects.
- **Paper + Folia.** `bukkit` holds the shared adapters, `paper` adds the dialog API, and `folia`
  replaces only scheduling and the global-thread check.
- **Executable gates.** ArchUnit layer/slice rules, source scans for forbidden APIs and package
  names, POM scope policy, flattened-POM and shaded-JAR assertions, error-code and debt checks,
  Javadoc and coverage reports.
- **A real data slice.** `Zero.data(Class)` with `Entity<String>`/`Entity<Long>`, an asynchronous
  single-writer JSON store, indexes, ordering, paging, transactions and flush-on-close.
- **Paper dialogs and localized items.** `Notice`, `Confirm` and `Form` use Paper's Dialog API;
  items support a controlled data-component allowlist and plugin-scoped markers. Folia reuses the
  same adapters.
- **API completeness for the daily 20%.** Query operators and repository batch methods, `Items`
  stack codecs, click-aware menus with in-place updates, typed dialog inputs, per-recipient message
  rendering and an injectable locale resolver; 72 of the 100 public types allowed by ADR-0010.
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
| M8 | Deferred-gap closure, UI/data ergonomics and the `0.4.0` release — **done** |
| **M9** (current) | Ten modules, three artifacts, Paper + Folia and the `0.5.0` release — **done** |

## Build from source

Requirements: **JDK 25** and network access for the first wrapper download. No global Maven is
needed; the repository pins Maven 3.9.11 through the wrapper.

```bash
export JAVA_HOME=/path/to/jdk-25          # Windows: set JAVA_HOME=...
./mvnw -B -ntp clean verify               # all gates
./mvnw -B -ntp -pl kernel test
./mvnw -B -ntp -pl distributions/distribution-universal -am package
./mvnw spotless:apply                     # apply google-java-format
```

`verify` prints the structure report to `distributions/distribution-universal/target/structure-report.md`
and `structure-report.json`. The shaded artifacts are
`distributions/distribution-universal/target/UltiKits-Zero-0.5.0.jar`,
`distributions/distribution-paper/target/UltiKits-Zero-Paper-0.5.0.jar` and
`distributions/distribution-folia/target/UltiKits-Zero-Folia-0.5.0.jar`.

Builds must run on JDK 25: the Enforcer rejects other JVMs with a clear message, because the format
gate and the Paper baseline are pinned together.

## Repository layout

| Path | Purpose |
| --- | --- |
| `kernel` | Platform-free contracts and mechanisms |
| `api` | Plugin-author contracts, ports and the `Platform` composition SPI |
| `data` | Platform-independent JSON data store |
| `bukkit` | Shared Bukkit-API adapters (no Paper-only API) |
| `paper` | Paper dialog rendering and the Paper platform entry |
| `folia` | Folia regionized runtime and the Folia platform entry |
| `bootstrap` | `Zero`/`ZeroBuilder`/`ZeroPlugin` and the composition root |
| `distributions/` | The three published artifacts, their shade/flatten config and repository gates |
| `docs/ultikits-zero-design.md` | The seed design document (Chinese, authoritative for intent) |
| `docs/adr/` | Architecture decision records |
| `docs/architecture/` | Owners, rule status, debt ledger |
| `PROJECT.md` | Repository invariants and workflow for contributors and coding agents |

## Integration

Choose **exactly one** artifact for your server family and exactly one access mode; mixing them
makes the classpath ambiguous.

| Artifact | Server | Platform entry |
| --- | --- | --- |
| `com.ultikits:UltiKits-Zero` | Paper and Folia (auto-detected) | `UniversalPlatform.create(this)` |
| `com.ultikits:UltiKits-Zero-Paper` | Paper only | `new PaperPlatform(this)` |
| `com.ultikits:UltiKits-Zero-Folia` | Folia only | `new FoliaPlatform(this)` |

Shade into the plugin:

```xml
<dependency>
  <groupId>com.ultikits</groupId>
  <artifactId>UltiKits-Zero</artifactId>
  <version>0.5.0</version>
</dependency>
```

Let Paper resolve it before `onEnable`:

```yaml
name: MyPlugin
main: com.example.myplugin.MyPlugin
version: '1.0.0'
api-version: '1.21'
libraries:
  - com.ultikits:UltiKits-Zero:0.5.0
```

Register the platform in `onEnable`:

```java
public final class MyPlugin extends ZeroPlugin {
    @Override
    protected Platform platform() {
        return UniversalPlatform.create(this);   // or new PaperPlatform(this) / new FoliaPlatform(this)
    }

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.myplugin");
    }
}
```

`paper-plugin.yml` supports the same idea through a `PluginLoader`; see the design document §2.4.
The shaded and `libraries` samples under `examples/` are built by CI. The real-server smoke scripts
(`scripts/paper-smoke.sh`, `scripts/folia-smoke.sh`) are wired to configurable downloads and are
skipped when the CI secrets are absent. Paper 26.3, Folia builds that expose the same Paper API,
Adventure 5.2.0, Java 25 and Minecraft API 1.21 are the supported platforms; Spigot remains a
non-goal.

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
