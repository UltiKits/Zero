# Compatibility policy

Status: pre-1.0. Baseline: `0.1.0` (M5 release). Owner: release owner. Review: every release.

This file is the single source of truth for **what is promised**. The design document explains why;
this page states the contract and the non-goals.

## 1. Platform baseline

| Item | Supported | Checked by |
| --- | --- | --- |
| Server | Paper `26.3.build.258-stable` | build dependency; MockBukkit activation IT |
| Java | 25 | Enforcer `[25,26)` |
| Text | Adventure `5.2.0` (provided by Paper) | dependency policy |
| Minecraft API version | `26.3` (declared by consumer plugins) | sample `plugin.yml` |

Only the single baseline above is promised. Supporting multiple Paper or Java versions requires a
test matrix and a separate decision; adding a version range without a matrix is explicitly banned.

## 2. Status of the public API

`0.1.0` exposes a **provisional** public surface: 59 top-level types covering `Zero`/`ZeroBuilder`/
`ZeroPlugin`, commands, configuration, messages, items, data and UI, listed in
`compatibility/api-index.json`. The index is the source of truth; exceeding 60 types fails the build.
Semver is not promised before 1.0: names may change in a minor release, but a public type is never
removed without a deprecation note and a changelog entry.

## 3. Access modes

A consumer must choose **exactly one** mode. Mixing them puts the same classes on two classpaths:

| Mode | Consumer change | First-start network | Relocatable |
| --- | --- | --- | --- |
| Shade | one `compile` dependency plus shade/relocate config | no | yes |
| `plugin.yml` `libraries` | one YAML line | yes (Paper resolves before `onEnable`) | no |
| `paper-plugin.yml` `loader` | a ~12-line `PluginLoader` plus one descriptor line | yes | no |

Facts that follow from Paper's classloader model:

1. Adventure, Gson, SnakeYAML and `paper-api` come from the server; the library never shades them.
2. A plugin JAR always wins over its library loader. Do not combine shade and `libraries`.
3. Each plugin has its own library loader; two plugins may load different Zero versions without
   sharing static state. This is why the library must not keep global mutable state.
4. `join-classpath` exposes another plugin's library classes. Treat Zero as private to the plugin
   that declares it.

Failure modes: a failed library resolution prevents the plugin from enabling; it is not a runtime
exception inside the plugin. Offline servers should use shade.

## 4. Class loading and relocation

- Shading `com.ultikits.zero` is supported and recommended; relocating Adventure, Gson, SnakeYAML or
  Paper types is forbidden because it changes the identity of server-provided classes.
- Resource paths are absolute (`/com/ultikits/zero/...`) so relocation does not break catalogs.
- Package names never appear as string literals and `META-INF/services` is never used, because shade
  relocation does not rewrite strings or service files.
- Two plugins may coexist on one server with different Zero versions; they must not communicate
  through Zero's classes.

## 5. Reload semantics

| Operation | Allowed | Not allowed |
| --- | --- | --- |
| `reloadConfigs()` | re-read bound configuration; keep the old snapshot on validation failure | rebuilding components or changing the data schema |
| `reloadMessages()` | reload catalogs and swap atomically | changing an existing message key's namespace |
| Plugin `/reload` | old commands become inert and a warning is logged | expecting a changed command tree to take effect |
| Adding commands after `onEnable` | never | `ZERO-1201` |

There is no partial reload: a slice that cannot reload is reported as retained, never silently kept.

## 6. Persistence and capacity (JSON backend, v1)

- Files live under `plugins/<Plugin>/data/<table>.json`; table names match `[a-z0-9_]+`.
- The whole table is loaded into memory at activation; queries run in memory; writes are queued and
  flushed asynchronously through a single writer.
- Writes are atomic: temporary file, `fsync`, rename. A corrupt file is renamed
  `<table>.corrupt-<timestamp>`, the table starts empty and reports `ZERO-3102`; it is never silently
  overwritten.
- Recommended ceiling: 100,000 rows or 50 MB per table. Above that, migrate to the v1.1 JDBC backend.
- There is no automatic schema migration in v1; added columns read as defaults, removed columns keep
  unknown fields, renamed columns need a manual migration.

## 7. Versioning and deprecation

- SemVer. `0.x` is experimental: binary and source compatibility are not promised; every release
  still documents breaking changes.
- 1.0 freezes the public surface. From then on, removing a type or member requires a major version,
  `@Deprecated(forRemoval = true)`, a replacement API, a migration row and at least one minor release.
- `-SNAPSHOT` builds are internal to `main`; they are never documented as consumer versions.
- Moving, renaming or splitting a public type is a compatibility event: new type, forwarding shell,
  migration row and at least one minor.

## 8. Non-goals

Spigot and Folia; Paper versions other than the baseline; cross-version reflection into CraftBukkit
or NMS; module systems, clouds, panels and admin commands; AOP transactions and agents; economy,
teleport, mail or notification domain services; reactive declarative GUIs; bStats; a testkit in 1.0.
