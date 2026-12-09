# Compatibility policy

Status: pre-1.0. Baseline: `0.5.0` (multi-platform architecture release). Owner: release owner. Review: every release.

This file is the single source of truth for **what is promised**. The design document explains why;
this page states the contract and the non-goals.

## 1. Platform baseline

| Item | Supported | Checked by |
| --- | --- | --- |
| Server | Paper `26.3.build.258-stable`; Folia builds that expose the same Paper API (including `io.papermc.paper.threadedregions.scheduler`) | build dependency; MockBukkit activation IT; Folia runtime lane |
| Java | 25 | Enforcer `[25,26)` |
| Text | Adventure `5.2.0` (provided by Paper/Folia) | dependency policy |
| Minecraft API version | `1.21` (declared by consumer plugins) | sample `plugin.yml` |
| Artifacts | `UltiKits-Zero` (universal), `UltiKits-Zero-Paper`, `UltiKits-Zero-Folia` | `PublishArtifactIT`, distribution isolation ITs |

Only the single Paper API baseline above is promised for both server families. Supporting another
Paper API version or another server family requires a test matrix and a separate decision; adding a
version range without a matrix is explicitly banned. Folia is supported through the same Paper API
classes, not through a separate Folia release train.

## 2. Status of the public API

`0.5.0` exposes an **experimental** public surface: top-level types covering `Zero`/`ZeroBuilder`/
`ZeroPlugin`, commands, configuration, messages, items, data and UI, plus the three platform entry
classes, listed in `compatibility/api-index.json`, which is also the single source for each type's
API status. The data contracts moved to `com.ultikits.zero.kernel.data` and `Entity` is generic
(`Entity<String>` or `Entity<Long>`); that was a `0.2.0` breaking change. `0.2.0` also added
`LocaleResolver` and `ClickKind`, item stack codecs, query operators and typed dialog inputs.
`0.4.0` added `UsageLimit`, `ConfigConverter`, `PlayerCache`, `ReloadReport` and `PagedMenu`;
`0.5.0` adds `Platform`, `CommandInstaller`, `ConfigBinder`, `PaperPlatform`, `FoliaPlatform` and
`UniversalPlatform`. ADR-0010 raises the budget to 100 types; the index is the source of truth and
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
- `@UsageLimit(SENDER)` refuses a second invocation from the same sender while one is in flight;
  `@UsageLimit(ALL)` refuses it for every sender, console included. The refusal is non-blocking: the
  sender receives `command.busy` and the invocation counts as handled. The lock is released when the
  route returns, throws or its asynchronous task completes; it is not a queue and never blocks the
  server thread. A busy refusal does not consume the cooldown.
- `@Cooldown` takes either a literal `value` (seconds) or a `key` registered through
  `ZeroBuilder.cooldown(String, IntSupplier)`. A key is resolved on every invocation, so a value read
  from configuration applies after a reload; a resolved value of zero or less disables the cooldown
  for that invocation. A provider that throws is reported as `ZERO-1106` and the invocation is
  refused.

### 2.2 Configuration and text

- Every field conversion/constraint error is reported in one `ZeroException` with `file:path`
  locations. No model field and no missing-key write changes when any field fails.
- `@Range` compares decimal fields as `double`; a non-finite value is rejected.
- `@Entry` supports `List<T>` and `Set<T>` for the same scalar types as scalar fields.
- `Text.of(key, args...)` and `Text.parsed(template, args...)` carry named arguments with the value.
  `Messages.render` merges them with call-site arguments; a call-site argument with the same name
  overrides the embedded one. Arguments survive item snapshots through `Items.encode` and
  `Items.read`.
- A registered `ConfigConverter` takes precedence over the built-in conversion table for its type
  and applies to `List<T>`/`Set<T>` elements. `read` returning null is a validation failure.
- `ConfigModel.save()` validates every entry first; a failure writes nothing. A success replaces
  existing values in place (preserving indentation and inline comments), appends missing keys with
  their declared comments, preserves unknown keys, and writes atomically. A path that is currently a
  YAML section is rejected with `ZERO-2101`; a write failure is `ZERO-2103`.
- Built-in configuration types additionally cover `Material`, `NamespacedKey` and `World` (by name).
- `ConfigModel.onReload()` runs after every successful reload — a direct `reload()`, `Zero.reload()`
  or a model reloaded by the report — and never during the initial bind. The new snapshot is already
  installed when it runs. A throwing hook is reported as a reload failure for that model; the snapshot
  is not rolled back because the reload itself succeeded.
- `Messages.sendTitle` renders the title and subtitle per recipient in that recipient's locale. The
  two-argument form uses 0.5 s in, 3 s stay and 1 s out; explicit durations must not be negative. The
  subtitle is required — pass `Text.plain("")` when only a title is wanted.
- `Messages.has(MessageKey)`/`has(String)` report whether the loaded catalog defines the path in any
  locale. Missing keys still render as the key and never throw.
- `Messages.send`, `render` and `sendActionBar` accept a catalog path string in addition to a
  `MessageKey`/`Text`; the path is resolved in the plugin namespace.

### 2.3 Data and UI

- A table opened for the first time inside `zero.dataStore().transaction(...)` joins that
  transaction's snapshot and commits or rolls back with it.
- `Repository.findFirst(query)` and `Repository.exists(query)` are convenience reads; they do not
  change query or index semantics.
- `DataStore.transactionReturning(Function)` commits when the callback returns and returns its value;
  a throw rolls back, exactly like `transaction(Consumer)`. The two are separate methods because an
  expression lambda such as `tx -> repository.save(row)` matches both shapes and an overload would be
  ambiguous.
- `Menu.Builder.onClose(...)` runs once when the session ends through a player close, `UiService.close`
  or a player quit. It is not called by the in-place `UiService.update`, by the update fallback that
  reopens the menu, or during plugin shutdown. A `Button.of(...)` action runs after the inventory is
  closed, so the close callback may run before that action.
- `Query.limit(int)` and `Query.offset(int)` form a result window applied after filtering and
  ordering. `query` returns the window, `page` pages inside it, `count` ignores it and
  `deleteAll(Query)` respects it. `Op.LIKE` compares string columns case-insensitively with `%` and
  `_`; there is no escape character and non-string values never match.
- `Button.refresh(...)` keeps the menu open while its action runs and is intended for
  `UiService.update` calls; `Button.of(...)` keeps the close-first behaviour. Fill buttons created
  by `Menu.Builder.fill(...)` are refreshing and inert.
- `PagedMenu` reserves the last row for navigation; page numbers are clamped, an empty menu has one
  page and a single-page menu has no navigation. Navigation uses refreshing buttons, so it re-renders
  in place without a close/open cycle.
- `UiService.isOpen(Player)` and `UiService.current(Player)` expose the session; the returned
  `Menu` is the immutable value last opened or updated.
- `Form.Builder.onCancel(...)` runs when the dialog's cancel button is pressed. A blank required
  field is not a cancellation: the form is shown again.
- `Form.TextField.initial` pre-fills the dialog input. It is a default, not a validation rule: a
  cleared or blank answer is submitted as the player entered it. The three-argument constructor
  creates a field with an empty initial value.
- `Menu.Builder.button(row, column, ...)` places a button by position instead of a slot index; a row
  outside `0..rows-1` or a column outside `0..8` is rejected. `Menu.Builder.fillBorder(...)` fills
  only the outer ring (first row, last row, first and last column) with inert refreshing buttons.
  An explicit button always wins; when both `fill` and `fillBorder` are used the border wins on the
  perimeter.

### 2.4 Runtime

- `@PlayerCache` on a `@Component/@Service` field removes the quitting player's entries. The field
  must be initialized to `Map<UUID, ?>`, `Set<UUID>` or `Map<?, UUID>`, must not be static and must
  not also be `@Autowired`; any other shape fails activation with `ZERO-4104`. Entries are held in
  memory only — no persistence or restore is promised, and the collection reference must not be
  replaced after activation.
- `Zero.reload()` runs on the server thread, reloads the catalog and every bound configuration
  model, and returns a `ReloadReport`. A failed model keeps its previous snapshot and does not stop
  the others; the report lists every configuration failure (catalog failures are logged). Components
  are not rebuilt. A call off the main thread is `ZERO-5001`; a call after `close()` is `ZERO-5002`.
- `@Scheduled` declares exactly one of a literal `period` or a `periodKey`; `delayKey` is optional.
  A key resolves through `ZeroBuilder.scheduleTicks(String, ToIntFunction<Zero>)`, which receives the
  running instance so it can read a bound configuration model. An unknown key, a resolved period of
  zero or less, or a provider that throws fails activation with `ZERO-4103`. A resolved delay below
  zero is treated as zero.
- `Zero.reload()` re-resolves every key-bound `@Scheduled` method after the configurations reload and
  restarts it with a fresh phase (the interval clock starts over). A provider that fails keeps the
  previous schedule and contributes a `ZERO-4103` entry to the report; literal `@Scheduled` methods
  are not touched.

## 3. Access modes

A consumer must first choose **exactly one** artifact for its server family (`UltiKits-Zero` for both,
`UltiKits-Zero-Paper`, or `UltiKits-Zero-Folia`), then **exactly one** access mode. Mixing modes puts
the same classes on two classpaths:

| Artifact | Server | Platform entry |
| --- | --- | --- |
| `UltiKits-Zero` | Paper and Folia (Folia detected at runtime) | `UniversalPlatform.create(this)` |
| `UltiKits-Zero-Paper` | Paper | `new PaperPlatform(this)` |
| `UltiKits-Zero-Folia` | Folia | `new FoliaPlatform(this)` |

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
- Project package names never appear as string literals and `META-INF/services` is never used,
  because shade relocation does not rewrite strings or service files. The universal platform entry
  probes `io.papermc.paper.threadedregions.RegionizedServer`; that is a server API class, not a
  project package, and it is intentionally not rewritten.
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
| `command.busy` | `command`, `route` | an `@UsageLimit` refusal |

UI default labels (`Confirm`'s confirm/cancel, a form's submit/cancel) are plain English values, not
catalog keys; pass localized `Text` values through the builders to translate them.

## 9. Non-goals

Spigot; Paper or Folia versions other than the shared Paper API baseline; entity- or chunk-scoped
region affinity in the public `Scheduler` surface; cross-version reflection into CraftBukkit or NMS;
module systems, clouds, panels and admin commands; AOP transactions and agents; economy, teleport,
mail or notification domain services; reactive declarative GUIs; bStats; a testkit in 1.0.
