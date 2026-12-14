# Compatibility policy

Status: pre-1.0. Baseline: `0.9.0` (temporary listeners and execution contexts). Owner: release owner. Review: every release.

Use this policy to choose a server and artifact, plan upgrades, or decide which operations can
run on a live server. See the [quick start](docs/quickstart.md) for installation and the
[error catalog](docs/error-codes/README.md) for recovery steps.

[Platform](#1-platform-baseline) · [API behavior](#2-status-of-the-public-api) ·
[Deployment](#3-access-modes) · [Reload](#5-reload-semantics) ·
[Persistence](#6-persistence-and-capacity-json-backend-v1) · [Upgrades](#7-versioning-and-deprecation) ·
[Message keys](#8-framework-message-keys)

## 1. Platform baseline

| Item | Supported | Checked by |
| --- | --- | --- |
| Server | Paper `26.3.build.258-stable` and Folia builds exposing the same Paper API, including `io.papermc.paper.threadedregions.scheduler` | Build dependency, MockBukkit activation tests and Folia runtime tests |
| Java | 25 | Enforcer `[25,26)` |
| Text | Adventure `5.2.0` (provided by Paper/Folia) | dependency policy |
| Minecraft API version | `1.21` (declared by consumer plugins) | sample `plugin.yml` |
| Artifact | `UltiKits-Zero-Paper` (Paper and Folia, backend selected at runtime) | `PublishArtifactIT`, `RelocationIT` |

The server promise covers only this Paper API baseline. The `api-version` field in a plugin
descriptor alone does not establish compatibility with older servers. Extending the baseline
requires a test matrix and a separate decision.

Folia uses the same API with a different runtime backend. `Scheduler.sync` submits work to the
global region scheduler and `Scheduler.runAsync*` uses the async scheduler. `zero.executors()`
adds explicit region and entity contexts on top of the same API; entity and region ownership still
apply, and using an executor does not make cross-region or global state safe. See
[Folia and region scheduling](website/content/docs/en/%28documentation%29/advanced/folia-and-regions.md) before declaring
`folia-supported: true`. The real-server CI steps depend on configured download URLs. A passing
build alone does not establish that a particular server binary was exercised.

## 2. Status of the public API

The [API index](compatibility/api-index.json) records the status of each public type. The
`0.9.0` surface is **experimental**. The progressive entry methods on `Zero` and `ZeroBuilder`
reuse the existing types. `ApiIndexTest` enforces a budget of 100 top-level types
([ADR-0010](docs/adr/0010-api-budget-and-v02-surface.md)). Packages ending in `.internal` carry
no compatibility guarantee.

For a version-by-version account, use the [changelog](CHANGELOG.md) and
[migration ledger](docs/deprecation.md). The [API reference](website/content/docs/en/api-reference/index.mdx)
covers the current signatures.

### 2.1 Command declarations and errors

- A parameter of type `CommandSender` or a subtype is the sender by default. `Player` restricts
  the route to players, `ConsoleCommandSender` to the console. `CommandSender` accepts both.
  Other subtypes are checked with `isInstance`.
- Use `@Sender` to declare the sender explicitly or `@Arg("player") Player target` to bind a
  player argument. Avoid combining those annotations on a single parameter.
- Generated help and tab completion hide routes the sender cannot use by permission, OP status or
  sender type. A declared `help` route takes precedence over generated help.
- A command body that throws is logged with `ZERO-1106` and the sender receives `command.error` on
  both the synchronous and asynchronous paths. Binding, permission and sender failures are not
  logged as execution failures.
- `ZeroBuilder` rejects duplicate argument parsers and suggestion keys at registration.
- `@UsageLimit(UsageLimit.Scope.SENDER)` refuses a second invocation of the same route from
  one sender while it is in flight. `@UsageLimit(UsageLimit.Scope.ALL)` refuses it for every
  sender, console included. The sender receives `command.busy` without waiting. The invocation
  counts as handled. Zero releases the lock when the route returns, throws or finishes its
  asynchronous task. A busy refusal does not consume the cooldown.
- `@Cooldown` takes either a literal `value` (seconds) or a `key` registered through
  `ZeroBuilder.cooldown(String, IntSupplier)`. A key is resolved at each cooldown check, so a value read
  from configuration applies after a reload. A resolved value of zero or less disables the cooldown
  for that invocation. A provider that throws is reported as `ZERO-1106` and the invocation is
  refused.

### 2.2 Configuration and text

- Every field conversion/constraint error is reported in one `ZeroException` with `file:path`
  locations. No model field and no missing-key write changes when any field fails.
- `@Range` compares decimal fields as `double`. A non-finite value is rejected.
- `@Entry` supports `List<T>` and `Set<T>` for the same scalar types as scalar fields.
- `Text.of(key, args...)` and `Text.parsed(template, args...)` carry named arguments with the value.
  `Messages.render` merges them with call-site arguments. A call-site argument with the same name
  overrides the embedded one. Arguments survive an item snapshot via `Items.render` and
  `Items.read` with the same marker. See §6 for the separate stack codec.
- A registered `ConfigConverter` takes precedence over the built-in conversion table for its type
  and applies to `List<T>`/`Set<T>` elements. `read` returning null is a validation failure.
- `ConfigModel.save()` validates every entry first. A failure writes nothing. A success replaces
  existing values in place (preserving indentation and inline comments), appends missing keys with
  their declared comments, preserves unknown keys and replaces the file via a temporary file.
  The writer requests an atomic move where the file system supports it. A path that is currently a
  YAML section is rejected with `ZERO-2101`. A write failure is `ZERO-2103`.
- Built-in configuration types additionally cover `Material`, `NamespacedKey` and `World` (by name).
- `ConfigModel.onBound()` runs once after initial binding with file values installed. Startup
  models are bound before the regular component initialization pass. An on-demand model binds
  during its first access. A throwing hook fails that bind. Use `onReload()` for subsequent
  successful reloads. See [reload semantics](#5-reload-semantics) for failure handling.
- `Messages.sendTitle` renders both parts per recipient in that recipient's locale. The default
  timing is 0.5 s in, 3 s stay and 1 s out. Explicit durations must be nonnegative. Pass
  `Text.plain("")` for a blank subtitle.
- `Messages.has(MessageKey)`/`has(String)` report whether the loaded catalog defines the path in any
  locale. Missing keys still render as the key and never throw.
- `Messages.send`, `render` and `sendActionBar` accept a catalog path string in addition to a
  `MessageKey`/`Text`. The path is resolved in the plugin namespace.

### 2.3 Data and UI

- A table opened for the first time inside `zero.dataStore().transaction(...)` joins that
  transaction's snapshot and commits or rolls back with it.
- `Repository.findFirst(query)` takes the first result inside the ordered query window.
  `exists(query)` tests `count(query) > 0` across all matching rows, ignoring the window.
- `DataStore.transactionReturning(Function)` returns the callback result after commit.
  `transaction(Consumer)` takes a callback without a result. Both restore the in-memory snapshots
  if the callback throws. See [writes and recovery](#writes-and-recovery) for commit failures.
- `Query.limit(int)` and `Query.offset(int)` form a result window after filtering and ordering.
  `query` returns the window, `page` pages inside it, `count` ignores it and `deleteAll(Query)`
  respects it. `Op.LIKE` compares string columns case-insensitively with `%` and `_`. There is
  no escape character and non-string values never match.
- `Menu.Builder.onClose(...)` runs once when the session ends through a player close, `UiService.close`
  or a player quit. It is not called by the in-place `UiService.update`, by the update fallback that
  reopens the menu, or during plugin shutdown. A `Button.of(...)` action runs after the inventory is
  closed, so the close callback may run before that action.
- Same-size `UiService.update` replaces the current menu and repaints its slots. Open a new
  inventory if the displayed title also needs to change.
- `Button.refresh(...)` keeps the menu open while its action runs and is intended for
  `UiService.update` calls. `Button.of(...)` keeps the close-first behaviour. Fill buttons created
  by `Menu.Builder.fill(...)` are refreshing and inert.
- `PagedMenu` reserves the last row for navigation. Page numbers are clamped, an empty menu has one
  page and a single-page menu has no navigation. Navigation uses refreshing buttons, so it re-renders
  in place without a close/open cycle.
- `UiService.isOpen(Player)` and `UiService.current(Player)` expose the session. The returned
  `Menu` is the immutable value last opened or updated.
- `Form.Builder.onCancel(...)` runs when the dialog's cancel button is pressed. A blank required
  field opens the form again without invoking the cancellation callback.
- `Form.TextField.initial` pre-fills the dialog input. A cleared optional field submits its
  blank answer even when an initial value was supplied. The three-argument constructor
  creates a field with an empty initial value.
- `Menu.Builder.button(row, column, ...)` places a button by position using a zero-based position. A row
  outside `0..rows-1` or a column outside `0..8` is rejected. `Menu.Builder.fillBorder(...)` fills
  only the outer ring (first row, last row, first and last column) with inert refreshing buttons.
  An explicit button always wins. When both `fill` and `fillBorder` are used the border wins on the
  perimeter.

### 2.4 Runtime

- `@PlayerCache` on a `@Component/@Service` field removes the quitting player's entries. The field
  must be initialized to `Map<UUID, ?>`, `Set<UUID>` or `Map<?, UUID>`, must not be static and must
  not also be `@Autowired`. Any other shape fails activation with `ZERO-4104`. Entries are held in
  memory only — no persistence or restore is promised, and the collection reference must not be
  replaced after activation. When the removed map value (`Map<UUID, ?>`) or map key (`Map<?, UUID>`)
  implements `AutoCloseable`, it is closed after removal. A failing close logs `ZERO-4105` and does
  not stop the remaining entries. `SignalScope` is `AutoCloseable`, so a `Map<UUID, SignalScope>` or
  a map of `AutoCloseable` session records releases every player's scope on quit.
- Cache cleanup runs on the quit event thread. On Folia, a close callback that requires the
  global thread needs explicit scheduling if the event runs in a region.
- `@Scheduled` takes a positive literal `period` or a `periodKey`. A literal delay must be
  nonnegative. A positive `delay` and a `delayKey` cannot be combined. Resolve keys through
  `ZeroBuilder.scheduleTicks(String, ToIntFunction<Zero>)`. An unknown key or a nonpositive
  resolved period fails activation with `ZERO-4103`. A throwing provider can also abort activation.
  A negative delay returned by a provider becomes zero. Use `async = true` for worker execution.
- See [reload semantics](#5-reload-semantics) for timing changes and failures. The
  [threading guide](website/content/docs/en/%28documentation%29/core-concepts/runtime-and-threading.md) covers service access
  and asynchronous callbacks.

### 2.5 Selection

- `zero.selection()` returns a `SelectionService` over players, entities and chunks. Group queries
  produce live selections. Terminal operations (`toList`, `count`, `exists`, `forEach`, `first`,
  `snapshot`) re-run the query, so a player joining, leaving or changing permission is visible on the
  next evaluation.
- `snapshot()` freezes membership and `first()` freezes zero or one reference. The captured
  membership may be read from any thread. The player, entity or chunk itself remains live.
  Live evaluation, resolving a UUID handle and reading or writing its properties require
  the global thread and fail with `ZERO-5005` otherwise. Obtaining an accessor or reading the
  UUID alone does not resolve the object.
- Online and permission selections sort by case-insensitive name, then UUID. Nearby selections
  sort by squared distance, then UUID. `entitiesOfType` and `entitiesInWorld` sort by UUID.
  `loadedChunksNear` sorts by squared chunk distance, then X and Z.
- Queries include only online players and loaded chunks. A query never loads a chunk.
  `entitiesNear` includes players. On an absent handle, `isPresent()` is false, `ifPresent`
  skips the action, and property reads and direct actions throw `NoSuchElementException`.
- Null required arguments cause a `NullPointerException` naming the parameter. A negative
  `limit`, a negative or non-finite radius and a blank permission node cause
  `IllegalArgumentException`.
- Live selection requires the global thread on Folia. Observe the server's region and entity
  ownership requirements as well.
- `PlayerHandle#execute` and `EntityHandle#execute` resolve the target on the global thread and
  then queue the action on the owning context. They fail with `ZERO-5005` off the global thread and
  with `NoSuchElementException` when the target is absent. Folia region handlers that already hold
  the live `Player` or `Entity` should use `zero.executors().entity(entity)` instead.

### 2.6 Signals

- `zero.signals()` returns the root `SignalScope`, which is also available through
  constructor injection. The root scope belongs to the `Zero` instance and is disposed by
  `close()`. The code that calls `fork()` owns the child scope. Closing a scope disposes its
  children first, then its nodes and close callbacks in reverse creation order. Cleanup failures
  are collected and logged with `ZERO-4207`.
- A `Signal` is writable state and a `ReadOnlySignal` is a readable view. `scope.computed(...)`
  runs on its first read and on the next read after invalidation. `scope.effect(...)` runs
  immediately. Subsequent invalidations run it synchronously after the outermost write or
  `batch(...)`. Effects can run even when the derived value compares equal. Guard side effects
  that should run only on a transition. A loop that fails to settle is reported as `ZERO-4206`.
- Writes, computed reads, effects and scope mutations require the global thread (`ZERO-4202`).
  A state signal allows snapshot reads on any thread. Values are shared by reference, so
  publish immutable values. Writes comparing equal by `Objects.equals` or a supplied predicate
  leave dependents unchanged. Null values are rejected.
- `Ref.watch` and `get()` track dependencies during evaluation. `peek()` reads without tracking.
  `Ref.onDispose` registers cleanup before reevaluation and at disposal. A `Ref` used outside
  its own evaluation fails with `ZERO-4204`. A node may depend on signals in its own scope or
  an ancestor. Sibling, descendant, self and external signal dependencies are rejected with
  `ZERO-4201`. A computed value must not write signals (`ZERO-4204`).
- `scope.async(scheduler, loader)` publishes `AsyncValue.Loading`, then `Data` or `Error`.
  Its loader runs asynchronously and must avoid live server state. Delivery runs on the global
  thread. `refresh()` retains the previous value during loading and discards superseded results.
  Closing the scope stops delivery. Inspect the async state for loader errors.
- Accessing disposed nodes fails with `ZERO-4203`. Closing during evaluation, a batch or effect
  dispatch fails with `ZERO-4204`. Creating nodes or disposing a subscription during evaluation
  also fails with `ZERO-4204`.

### 2.7 Progressive activation

- A `ZeroPlugin` subclass only extends the base class: `platform()` defaults to
  `PaperPlatform.create(this)`, which selects the Folia backend on a Folia server. Override it to
  supply a custom `Platform`. `configure(...)` is optional. Zero closes the instance even if
  `onZeroEnabled` or `onZeroDisabled` throws.
- A plain `JavaPlugin` calls `Zero.builder(this, PaperPlatform.create(this))` and owns `close()`,
  or implements `PlatformFactory` to use the one-argument builder. The
  [lifecycle guide](website/content/docs/en/%28documentation%29/core-concepts/lifecycle.md) shows both shutdown paths.
- `ZeroBuilder.scan(...)` is optional. `enable()` with no scan and no declaration is valid and
  creates an instance whose services start on first use. `ZeroPlugin` still scans its main-class
  package by default.
- `ZeroBuilder.command(Class)`, `component(Class)` and `config(Class)` declare one class each. The
  class is validated, constructed, injected and closed exactly like a scanned class. Explicit and
  scanned declarations are merged by class name. A class found twice is installed once. Declaring a
  class without the matching annotation fails immediately with `IllegalArgumentException`. Shape
  errors are aggregated into the activation `ZeroException`.
- The runtime and scheduler exist from startup. Other services are created by declarations
  that need them, injection or first access. For example, installing commands loads messages.
  A plugin using signals alone leaves the catalog, UI and store unopened.
- The first call that creates the UI, `data(...)`/`dataStore()` or an undiscovered configuration
  model must run on the global thread (`ZERO-5001`). `messages()`, `items()`, `selection()`,
  `signals()` and `executors()` may be initialized on the caller's thread. Once initialization
  happened, each service follows its own thread contract.
- `zero.config(T)` binds an undiscovered `@ConfigFile` model on the global thread and adds it to
  `zero.reload()`. A model injected by a component must be declared with `builder.config(T)` or
  discovered by the scan, because injection happens during activation.
- Once `close()` starts, a not-yet-created closeable service refuses to initialize with `ZERO-5002`.
  An existing service is closed in the normal order. `@PreDestroy` callbacks must only use services
  that already exist.
- A declaration that fails activation still rolls back the completed steps, including any lazily
  created data store or signal scope. Rollback releases the store’s lock on `.lock`.

### 2.8 Temporary listeners

- `zero.listener(EventClass)` returns a `ZeroListener.Builder`; `build()` creates an unregistered
  handle and `register()` installs it. A component that implements `Listener` remains the choice for
  listeners that live as long as the plugin. A temporary listener handles the next matching event,
  a bounded number of events or a deadline.
- Order per matching event: filter, then handler. A filter that returns `false` skips the handler and
  keeps the listener registered. A handler that returns `true` unregisters after that event.
  `priority` and `ignoreCancelled` map directly to the server registration. An event skipped by
  `ignoreCancelled` does not consume the listener.
- `expiresAfter(Ticks)` unregisters the listener when the duration passes without a handled event.
  The countdown starts at `register()`, restarts when the handle is registered again, and is
  cancelled by `unregister()`.
- `register()` must run on the global thread; otherwise it throws `ZERO-5001`. Building,
  `unregister()` and `isRegistered()` work on any thread, and the filter and handler run on the
  event thread, which is asynchronous for asynchronous events. A handler that runs off the global
  thread must not touch world state.
- A filter or handler that throws a `RuntimeException` is logged and ignored; the listener stays
  registered and other listeners still run. The dispatch never rethrows into the event system.
- Registration is idempotent, removal is idempotent, and the same handle may be registered again
  after removal. `Zero.close()` removes every temporary listener that is still registered, before
  components close. Using the builder or registering after close throws `ZERO-5002`.
- A custom `Platform` implementation must return a `ListenerRegistrar` from
  `Platform#listenerRegistrar()`; the built-in Paper and Folia platforms share the Bukkit
  implementation, which uses one marker listener per registration. The port is the ninth platform
  port ([ADR-0020](docs/adr/0020-temporary-listener-api.md)).

### 2.9 Execution contexts

- `zero.executors()` returns an `ExecutionService`, also available through constructor injection.
  `global()` is the Paper main thread or the Folia global region thread; `async()` is a worker pool;
  `region(location)` owns the chunk containing the captured location; `entity(entity)` follows one
  entity and retires when it is removed. There is no `main()` executor and no blocking
  `join()/get()`.
- `Executor.execute` and `executeLater` always queue; they never run inline, even when
  `isCurrent()` is true. `isCurrent()` only reports whether the calling thread currently owns that
  context. On Paper the synchronous contexts report true on the main thread; on Folia each region
  reports only on its own tick thread; `async()` always reports false.
- `Executor.submit(Supplier)` returns a non-blocking `Execution`. `then` runs on the producing
  context; `thenOn(Executor|Entity|Handle)` runs on the target context; `onError` runs on the
  producing context and receives the original cause. A supplier must return a non-null value; use
  `Optional` for absence. Callback failures are logged with `ZERO-5006` (or the original
  `ZeroException` code) and do not fail the completed execution.
- `thenOn(Entity)` skips a retired entity. `thenOn(Handle)` resolves the handle on the global thread
  and skips an absent target; prefer the live entity overload to avoid the extra global hand-off.
  Cancellation cancels the upstream task and suppresses callbacks that have not started; it does not
  interrupt a running supplier.
- A region executor with an unloaded world fails with `ZERO-5006`. Submitting after `Zero.close()`
  fails with `ZERO-5002`. A region or entity executor grants ownership of that chunk or entity only;
  it does not make other regions, global configuration, repositories, signals or cross-entity state
  safe.

## 3. Access modes

Choose one distribution and one way to put it on the plugin classpath. Zero is a library.
Install the consumer plugin in the server's plugins folder.

| Artifact | Server | Platform entry |
| --- | --- | --- |
| `UltiKits-Zero-Paper` | Paper and Folia (Folia detected at runtime) | `extends com.ultikits.zero.platform.paper.ZeroPlugin` |

| Mode | Consumer change | First-start network | Relocatable |
| --- | --- | --- | --- |
| Shade | one `compile` dependency plus shade/relocate config | no | yes |
| `plugin.yml` `libraries` | `provided` dependency plus YAML coordinate | yes on a cold cache | no |
| `paper-plugin.yml` `loader` | `provided` dependency plus a `PluginLoader` and descriptor entry | yes on a cold cache | no |

Shading and server-side loading together can put the same class on two classpaths. A failed library
resolution can prevent `onEnable` from running. For offline deployments, shade the library.
A server-side resolver needs access to the exact published version or an appropriate server cache.

## 4. Class loading and relocation

- When shading, relocate `com.ultikits.zero` under a unique plugin package. Keep Adventure,
  Gson, SnakeYAML and Paper types on the server classpath to preserve type identity.
- The project avoids package-name literals and service descriptors that would depend on a
  shade plugin rewriting them. `PaperPlatform` probes the server class
  `io.papermc.paper.threadedregions.RegionizedServer`, which retains its original name.
- Catalogs are files under the plugin data folder. A bundled default must be copied there
  before first use. Relocating classes does not install catalog files.
- Keep Zero private to each consumer. Two plugins can use different versions, but cross-plugin
  interfaces should avoid passing Zero objects. A shared classpath can expose classes from
  another plugin and defeat isolation.

## 5. Reload semantics

Call `zero.reload()` on the global thread. Off-thread calls fail with `ZERO-5001`. Calls after
close fail with `ZERO-5002`. The runtime performs these operations in order.

| Stage | Result | Failure behavior |
| --- | --- | --- |
| Catalog | Load messages, initializing the facade if needed. | Malformed YAML retains the prior catalog. A missing or empty directory clears the catalog. Check logs for `ZERO-5004`. |
| Bound configurations | Attempt every bound model independently, including models bound on demand. | Validation failure keeps the previous values. A throwing `onReload()` is reported after the new values are installed. Other models continue. |
| Key-bound schedules | Re-resolve `periodKey` or `delayKey` and restart from a fresh delay. | A provider failure retains the old timing and adds `ZERO-4103` to the report. Literal-only tasks continue unchanged. |

`ReloadReport.configs()` counts successful model reloads. `messageEntries()` counts entries in
the active catalog. `failures()` contains configuration and schedule diagnostics. A successful
report can coexist with catalog warnings.

A direct `ConfigModel.reload()` affects that model alone and calls its reload hook after binding.
A direct `Messages.reload()` only affects catalogs. Neither rebuilds the container, commands,
repositories or UI sessions. The command installer rejects a second installation with
`ZERO-1201`. Disable makes old commands inert. Restart the server to adopt a plugin build
with different declarations.

## 6. Persistence and capacity (JSON backend, v1)

Use the global thread for repository operations, including reads and transactions.
Repository results contain live entities. Copy plain values before passing work to an async task.

### Storage and queries

- By default, each table lives in `plugins/<Plugin>/data/<table>.json`. Table names match
  `[a-z0-9_]+`. `ZeroBuilder.data(...)` changes the directory relative to the plugin folder.
  One live store holds the directory lock. A competing open fails with `ZERO-3106`.
- The first `zero.data(Class)` access loads an entire table. The first equality predicate
  selects candidates through an in-memory column index, built on demand. With no equality
  predicate, the query scans the table. Filtering and ordering happen before windowing and paging.
- The format is `{ "version": 1, "table": "...", "rows": [...] }`. Legacy bare arrays are
  upgraded on write. Missing identifiers are assigned UUID strings for `Entity<String>` or
  the next available value above the current maximum for `Entity<Long>`.
- Keep tables within the recommended **100,000 rows or 50 MB per table**, whichever comes first.
  These are planning guidelines from the [design record](docs/ultikits-zero-design.md).
  Measure your workload before approaching them. Zero ships only a JSON backend.
  See [performance and capacity](website/content/docs/en/%28documentation%29/advanced/performance-and-capacity.md).

### Writes and recovery

- Normal writes change memory immediately. One asynchronous writer coalesces pending table
  writes. `flush()` waits for the writer, with a five-second default timeout configurable via
  `ZeroBuilder.dataFlushTimeout(...)`. `close()` writes all open tables synchronously and
  releases the lock. The flush timeout does not bound shutdown duration.
- A transaction spans one store. Nested transactions are rejected. If its callback throws,
  the store restores the in-memory snapshots. Reacquire entities after rollback. Commit marks
  tables for writing and waits for a flush. A flush failure after commit requires investigation.
  No crash-atomic guarantee spans multiple files.
- The writer forces the temporary file to disk and requests an atomic replacement. If the file
  system does not support atomic moves, it falls back to a regular replacement. A corrupt file
  is quarantined as `<table>.json.corrupt-<timestamp>` and logged with `ZERO-3102`. The table
  starts empty on successful quarantine. If quarantine fails, opening the table fails.
- Added columns take entity defaults when missing. Unknown columns are preserved on existing
  rows. Plan manual migration for renamed columns, ID changes or switching backends.
- `Items.encode` and `Items.decode` use Base64 of the server's versioned item bytes. Paper
  handles supported data migrations. Treat this as server-specific persistence.

## 7. Versioning and deprecation

- In `0.x`, minor releases may change source or binary compatibility. Public type removals
  require a deprecation note, replacement and [changelog](CHANGELOG.md) entry. Review the
  [migration ledger](docs/deprecation.md) and recompile when upgrading.
- From 1.0, removing a public type or member requires a major version,
  `@Deprecated(forRemoval = true)`, a replacement API, a migration row and at least one minor
  release of notice. Moving, renaming or splitting a public type also calls for a forwarding
  shell during the transition.
- `-SNAPSHOT` builds are for internal development on `main`. Consumer examples use release versions.

## 8. Framework message keys

Framework replies use the plugin catalog first. If the key is absent from the entire catalog,
the framework supplies an English fallback. These keys are reserved.

| Key | Placeholders | Used by |
| --- | --- | --- |
| `command.processing` | — | an `@Async` route before it runs |
| `command.cooldown` | `seconds` | a `@Cooldown` rejection |
| `command.error` | `code`, `message` | every command failure receipt |
| `command.help.header` | `command`, `description` | the generated root help |
| `command.help.line` | `command`, `usage`, `description` | one generated route line |
| `command.help.none` | — | a root with no visible routes |
| `command.busy` | `command`, `route` | an `@UsageLimit` refusal |

Default UI labels use plain English. For a `Confirm`, supply localized values with
`Confirm.Builder.labels(...)`.

## 9. Non-goals

- Spigot and server versions outside the shared Paper API baseline.
- Automatic ownership inference or implicit thread hopping that hides Folia's region boundaries;
  region and entity work must use the explicit `zero.executors()` contexts. Cross-version
  CraftBukkit or NMS reflection is also out of scope.
- Plugin modules, cloud services, control panels, admin commands, agents and AOP transactions.
- Built-in economy, teleport, mail or notification services. The [cookbook](docs/cookbook.md)
  shows how to implement these in a consumer plugin.
- Reactive declarative GUIs, bStats and a separate testkit in 1.0.
