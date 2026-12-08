# UltiKits Zero

[![CI](https://github.com/UltiKits/Zero/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/UltiKits/Zero/actions/workflows/ci.yml)

A strictly layered, zero-dependency Paper plugin library: typed commands, configuration, messages,
items, data, UI, scheduling and diagnostics — without a plugin host, a module loader or a cloud
surface.

> **Status: M4 in progress (`0.1.0-SNAPSHOT`).** The container, lifecycle, entry API, scheduler,
> typed commands, YAML configuration, messages, rich items, JSON data stores and UI menus/forms are
> implemented and tested. The standalone sample in `examples/zero-demo` builds against the published
> artifact. Release gates and the public API freeze remain; nothing on this page is a released
> contract yet.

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

## What M0 ships

- **Four Maven modules, one published artifact.** `kernel` (no Paper on its classpath), `game`
  (plugin-author contracts), `platform` (the only layer allowed to call Bukkit), `distribution`
  (composition root, published as `com.ultikits:UltiKits-Zero`).
- **Compile-enforced layer direction.** `kernel` has no `paper-api`; `game` has no `platform`;
  `platform` has no `bootstrap`; Enforcer forbids the reverse edges.
- **Executable gates.** ArchUnit layer/slice rules, source scans for forbidden APIs and package
  names, POM scope policy, flattened-POM and shaded-JAR assertions, error-code and debt checks.
- **Self-tested gates.** Every architecture and source rule is proven to fire on a fixture, so an
  empty repository cannot make the gates vacuously green.
- **CI and review templates.** `./mvnw -B -ntp clean verify` on JDK 25, a separate kernel lane,
  structure reports, PR checklist and issue forms.

## Roadmap

| Milestone | Scope |
| --- | --- |
| **M0** (current) | Governance, 4-module skeleton, gates, CI |
| M1 | Kernel runtime (container, lifecycle, ledger, diagnostics, scanner), `Zero`/`ZeroBuilder`/`ZeroPlugin`, sample plugin, first command/config/message — **done** |
| M2 | Command, configuration and text slices — **done** |
| M3 | Items and JSON data storage |
| M4 | Inventory UI, dialogs, scheduling and event scanning |
| M5 | Relocation and `libraries` ITs, benchmarks, docs, `0.1.0` release gate |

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
`ultikits-zero-distribution/target/UltiKits-Zero-0.1.0-SNAPSHOT.jar`.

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

## Planned integration (from M1)

Choose **exactly one** access mode; mixing them makes the classpath ambiguous.

Shade into the plugin:

```xml
<dependency>
  <groupId>com.ultikits</groupId>
  <artifactId>UltiKits-Zero</artifactId>
  <version>0.1.0</version>
</dependency>
```

Let Paper resolve it before `onEnable`:

```yaml
name: MyPlugin
main: com.example.myplugin.MyPlugin
version: '1.0.0'
api-version: '26.3'
libraries:
  - com.ultikits:UltiKits-Zero:0.1.0
```

`paper-plugin.yml` supports the same idea through a `PluginLoader`; see the design document §2.4.
Paper, Adventure, Java 25 and Minecraft 26.3 are the only supported platform; Spigot and Folia are
explicit non-goals.

## Governance

- [Design document](docs/ultikits-zero-design.md) — scope, layers, slices, rules, milestones.
- [PROJECT.md](PROJECT.md) — invariants, build and review workflow.
- [COMPATIBILITY.md](COMPATIBILITY.md) — what is promised, and what is not.
- [ADR index](docs/adr/README.md) — the five decisions M0 rests on.
- [Rules](docs/architecture/rules.md) — every rule, its checker and its M0 status.
- [Error codes](docs/error-codes/README.md) — code segments and logging format.

## License

MIT © 2026 UltiKits.
