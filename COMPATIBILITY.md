# Compatibility policy

Status: pre-1.0. Baseline: `0.3.0` (M7 developer-experience completion). Owner: release owner. Review: every release.

This file is the single source of truth for **what is promised**. The design document explains why;
this page states the contract and the non-goals.

## 1. Platform baseline

| Item | Supported | Checked by |
| --- | --- | --- |
| Server | Paper `26.3.build.258-stable` | build dependency; MockBukkit activation IT |
| Java | 25 | Enforcer `[25,26)` |
| Text | Adventure `5.2.0` (provided by Paper) | dependency policy |
| Minecraft API version | `1.21` (declared by consumer plugins) | sample `plugin.yml` |

Only the single baseline above is promised. Supporting multiple Paper or Java versions requires a
test matrix and a separate decision; adding a version range without a matrix is explicitly banned.

## 2. Status of the public API

`0.3.0` exposes a **provisional** public surface: 61 top-level types covering `Zero`/`ZeroBuilder`/
`ZeroPlugin`, commands, configuration, messages, items, data and UI, listed in
`compatibility/api-index.json`. The data contracts moved to `com.ultikits.zero.kernel.data` and
`Entity` is now generic (`Entity<String>` or `Entity<Long>`); this is a `0.2.0` breaking change.
`0.2.0` also adds `LocaleResolver` and `ClickKind`, item stack codecs, query operators and typed
dialog inputs. ADR-0010 raises the budget to 100 types; the index is the source of truth and
exceeding 100 types fails the build.
Semver is not promised before 1.0: names may change in a minor release, but a public type is never
removed without a deprecation note and a changelog entry.

### 2.1 Command declarations and errors

- A route parameter whose type is a `CommandSender` subtype and that has no `@Arg` is the sender:
  `Player` is player-only, `ConsoleCommandSender` is console-only, `CommandSender` accepts both, and
  any other subtype is checked with `isInstance`.
- `@Sender` remains valid and is optional; `@Arg` always makes the parameter a route argument, so
  `@Arg Player target` selects a target player rather than the sender.
- Generated help and tab completion hide routes the sender cannot use by permission, OP status or
  sender type. A declared `help` route takes precedence over generated help.
- A command body that throws is logged with `ZERO-1106` and the sender receives `command.error` on
  both the synchronous and asynchronous paths. Binding, permission and sender failures are not
  logged as execution failures.
- `ZeroPlugin` closes its instance when `onZeroEnabled` or `onZeroDisabled` throws; `ZeroBuilder`
  rejects duplicate argument parsers and suggestion keys instead of silently replacing them.

### 2.2 Configuration and text

- Every field conversion/constraint error is reported in one `ZeroException` with `file:path`
  locations. No model field and no missing-key write changes when any field fails.
- `@Range` compares decimal fields as `double`; a non-finite value is rejected.
- `@Entry` supports `List<T>` and `Set<T>` for the same scalar types as scalar fields.
- `Text.of(key, args...)` and `Text.parsed(template, args...)` carry named arguments with the value.
  `Messages.render` merges them with call-site arguments; a call-site argument with the same name
  overrides the embedded one. Arguments survive item snapshots through `Items.encode` and
  `Items.read`.

### 2.3 Data and UI

- A table opened for the first time inside `zero.dataStore().transaction(...)` joins that
  transaction's snapshot and commits or rolls back with it.
- `Repository.findFirst(query)` and `Repository.exists(query)` are convenience reads; they do not
  change query or index semantics.
- `Menu.Builder.onClose(...)` runs once when the session ends through a player close, `UiService.close`
  or a player quit. It is not called by the in-place `UiService.update`, by the update fallback that
  reopens the menu, or during plugin shutdown. A button action runs after the inventory is closed,
  so the close callback may run before that action.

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
| `ConfigModel.reload()` | re-read bound configuration; keep the old snapshot on validation failure | rebuilding components or changing the data schema |
| `Messages.reload()` | reload catalogs and swap atomically | changing an existing message key's namespace |
| Plugin `/reload` | old commands become inert when the plugin is disabled | expecting a changed command tree to take effect |
| Adding commands after `onEnable` | never | `ZERO-1201` |

There is no partial reload: a slice that cannot reload is reported as retained, never silently kept.

## 6. Persistence and capacity (JSON backend, v1)

- Files live under `plugins/<Plugin>/data/<table>.json`; table names match `[a-z0-9_]+`.
- Tables open lazily on the first `zero.data(Class)` access. The whole table is loaded into memory;
  equality queries use an in-memory index, the ordering operators (`ne`, `gt`, `gte`, `lt`, `lte`,
  `in`) scan the table, and ordering is applied before paging. `zero.dataStore()` exposes the store
  for multi-table `transaction(...)` and `flush()`. A table first opened inside a transaction joins
  that transaction.
- Writes are applied to memory immediately and persisted asynchronously through a single writer.
  `flush()` waits for the writer; `close()` flushes synchronously with a five-second default timeout.
- Writes are atomic: temporary file, `fsync`, atomic rename. A corrupt file is renamed
  `<table>.json.corrupt-<timestamp>`, the table starts empty and reports `ZERO-3102`; it is never
  silently overwritten. A data directory can only be opened by one live store (`ZERO-3106`).
- The on-disk format is `{ "version": 1, "table": "...", "rows": [...] }`; legacy bare-array files
  are upgraded on the next write. Identifiers are UUID strings (`Entity<String>`) or auto-increment
  longs (`Entity<Long>`).
- Recommended ceiling: 100,000 rows or 50 MB per table. Above that, migrate to the v1.1 JDBC backend.
- There is no automatic schema migration in v1; added columns read as defaults, removed columns keep
  unknown fields, renamed columns need a manual migration. Additions that need a different ID type or
  a backend switch require a manual migration.
- `Items.encode` / `Items.decode` persist an arbitrary `ItemStack` as Base64 of Paper's versioned NBT
  bytes; the server migrates the payload across Minecraft versions. The format is not a cross-server
  protocol and changes with the server implementation, not with Zero.

## 7. Versioning and deprecation

- SemVer. `0.x` is experimental: binary and source compatibility are not promised; every release
  still documents breaking changes. `0.2.0` moves the data contracts to `kernel.data`, makes
  `Entity` generic and moves the JSON backend to `platform.data.json.internal`.
- 1.0 freezes the public surface. From then on, removing a type or member requires a major version,
  `@Deprecated(forRemoval = true)`, a replacement API, a migration row and at least one minor release.
- `-SNAPSHOT` builds are internal to `main`; they are never documented as consumer versions.
- Moving, renaming or splitting a public type is a compatibility event: new type, forwarding shell,
  migration row and at least one minor.

## 8. Framework message keys

Framework replies are sent through the plugin catalog first and fall back to English when the plugin
does not define the key. The reserved keys are part of the behaviour contract:

| Key | Placeholders | Used by |
| --- | --- | --- |
| `command.processing` | — | an `@Async` route before it runs |
| `command.cooldown` | `seconds` | a `@Cooldown` rejection |
| `command.error` | `code`, `message` | every command failure receipt |
| `command.help.header` | `command`, `description` | the generated root help |
| `command.help.line` | `command`, `usage`, `description` | one generated route line |
| `command.help.none` | — | a root with no visible routes |

UI default labels (`Confirm`'s confirm/cancel, a form's submit/cancel) are plain English values, not
catalog keys; pass localized `Text` values through the builders to translate them.

## 9. Non-goals

Spigot and Folia; Paper versions other than the baseline; cross-version reflection into CraftBukkit
or NMS; module systems, clouds, panels and admin commands; AOP transactions and agents; economy,
teleport, mail or notification domain services; reactive declarative GUIs; bStats; a testkit in 1.0.
