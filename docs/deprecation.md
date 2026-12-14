# Deprecation and migration ledger

Status: active. Baseline: `0.9.0`.

`0.x` releases are experimental, but a public type is still never removed without a changelog entry
and a replacement. From 1.0, removal requires `@Deprecated(forRemoval = true)`, a replacement API, a
migration row and at least one minor release.

Start at the first minor version after your current one and review every intervening section.
The [release checklist](../website/content/docs/en/development/releases/index.md) links to the individual notes.
For an UltiTools module, use the [module migration guide](migration/ultitools.md).

## 0.2.0 breaking changes

| Item | Old | New | Migration |
| --- | --- | --- | --- |
| Data contracts | `com.ultikits.zero.game.data.*` | `com.ultikits.zero.kernel.data.*` | change the import; the API names are the same |
| `Entity` | non-generic, String id | `Entity<ID>` | `extends Entity<String>` or `extends Entity<Long>` |
| `Repository` | `Repository<T>` | `Repository<T, ID>` | declare the id type |
| Store construction | `new DataStore(path, types...)` | `zero.data(Class)` | let the composition root own the store |
| Item marker | shared `zero:` keys | `ItemMarker.forPlugin(plugin)` | use the plugin-scoped instance for new items |
| Item rendering | `Items.render` static only | `Zero.items()` / `ItemRenderer` | inject the renderer when you need locale or plugin markers |
| UI notice/confirm/form | chat / chest | Paper dialogs | the public value objects are unchanged |
| UI button action | `Button.action()` | `Button.click(Player, ClickKind)` | use `Button.of(icon, (player, kind) -> ...)`; the backend calls `click` |
| Form field builder | `Form.Builder.field(key, label, required)` | `Form.Builder.text(key, label, required)` | rename the builder call |
| Form field model | `Form.Field` record | sealed `Form.TextField` / `ToggleField` / `NumberField` / `ChoiceField` | `fields()` still returns `Field`; pattern-match the concrete type |
| Query condition | `Condition(column, value)` | `Condition(column, op, value)` | the two-argument constructor and `where/and(column, value)` still mean equality; read `op()` |
| Message sending | one render for the whole audience | one render per recipient | no call-site change; a forwarding audience now localizes per player |

## 0.3.0 behavior changes

These are not deprecations; they are behaviour changes worth calling out because they are visible to
existing consumers:

| Item | Before | After |
| --- | --- | --- |
| Sender parameters | every route parameter needed `@Arg` or `@Sender` | an unannotated `CommandSender` subtype is inferred; `@Arg` still wins |
| Explicit `help` route | generated help swallowed `/root help` | a declared `help` route runs; generated help is only the fallback |
| Command body failure | sender got a receipt but the failure was not logged on the synchronous path | logged with `ZERO-1106` and the receipt is still sent |
| Duplicate builder registrations | last parser/suggestion silently won | `IllegalArgumentException` at configuration time |
| Configuration field failure | first error aborted binding | all field errors are reported; no field or missing-key write changes |
| Transaction table opening | opening a new table inside the callback failed | the table joins the transaction snapshot |
| Menu session | no close hook | `onClose` runs once for a real close, not for in-place update |
| `ZeroPlugin` lifecycle | a failing callback could leave `Zero` running | the instance is closed before the failure propagates |

## 0.4.0 behavior changes

| Item | Before | After |
| --- | --- | --- |
| `Scheduler.sync` | `void` | returns the scheduled `TaskHandle`; existing call sites compile unchanged, but a binary built against 0.3.0 must be recompiled |
| `@Cooldown` | `value()` was required and positive | `value()` defaults to `0`, `key()` selects a provider; a declaration without a positive value or a key is now rejected at activation instead of silently disabling the cooldown |
| `Form` cancel | the cancel button ran nothing | it runs `Form.Builder.onCancel(...)`; a blank required field still re-opens the form |
| `Query.count(Query)` | counted the result of `query(...)` | ignores `offset`/`limit`; `query(...)` applies the window and `page(...)` pages inside it |
| `Button` click | every button closed the menu before its action | `Button.refresh(...)` keeps the menu open; `Button.of(...)` keeps the old behaviour |
| `Zero.reload()` | no API | reloads the catalog and every bound configuration, returns `ReloadReport`, and must run on the server thread |
| `@Scheduled` | `period` was required and only literal | `period` is optional; exactly one of `period`/`periodKey` is required, and an unknown key or a non-positive resolved period fails activation with `ZERO-4103` |
| `@Scheduled` key-bound timing | not available | a `periodKey`/`delayKey` task is resolved at activation and re-resolved by `Zero.reload()`, which restarts it with a fresh phase; a failing provider keeps the previous schedule and appears in the report |
| `Form.TextField` | three components | four components with `initial`; the three-argument constructor still compiles, but a binary built against `0.3.0` must be recompiled |
| `Zero.reload()` and schedules | scheduled tasks were never touched | key-bound scheduled tasks are rescheduled; literal tasks are not |
| `Menu.Builder` | slot-index buttons only | `button(row, column, ...)`, `fillBorder(...)` and `Form.Builder.text(..., initial)` are additive |

No public type or method was removed in `0.4.0`.

## 0.5.0 breaking changes

| Item | Old | New | Migration |
| --- | --- | --- | --- |
| `game` package | `com.ultikits.zero.game.*` | `com.ultikits.zero.api.*` | change the import; the type names are unchanged |
| Data implementation | `com.ultikits.zero.platform.data.*` | `com.ultikits.zero.data.*` | implementation only; consumers use `Zero.data`/`dataStore` |
| Entry | `Zero.builder(JavaPlugin)` | `Zero.builder(JavaPlugin, Platform)` | construct a platform entry and pass it |
| `ZeroPlugin` | only `configure(...)` was required | `platform()` is abstract too | return `UniversalPlatform.create(this)`, `new PaperPlatform(this)` or `new FoliaPlatform(this)` |
| Artifacts | one `UltiKits-Zero` coordinate | `UltiKits-Zero`, `UltiKits-Zero-Paper`, `UltiKits-Zero-Folia` | pick the artifact matching the server family |
| Module directories | `ultikits-zero-kernel`/`-game`/`-platform` | `kernel`/`api`/`data`/`bukkit`/`paper`/`folia` | build scripts and IDE modules only |
| UI port | `UiBackend` had no shutdown | `UiBackend.shutdown()` is a default method | existing implementations compile unchanged |

No public type was removed in `0.5.0`; `Zero.builder(JavaPlugin)` was replaced by the two-argument
overload and the adapter classes were renamed, but those adapter classes were never public API.

## 0.6.0 breaking changes

| Item | Old | New | Migration |
| --- | --- | --- | --- |
| Platform entries | `final class PaperPlatform` / `FoliaPlatform` / `UniversalPlatform` | plugin entry `interface` implemented by the main class | `class MyPlugin extends ZeroPlugin implements PaperPlatform {}`; remove the `platform()` override |
| Platform construction | `new PaperPlatform(this)` / `new FoliaPlatform(this)` | `PaperPlatform.create(this)` / `FoliaPlatform.create(this)`; `UniversalPlatform.create(this)` is unchanged | custom lifecycles and tests call the static factory; `PaperPlatform.create(plugin, runtime)` replaces the two-argument constructor |
| `ZeroPlugin.platform()` | `protected abstract` | concrete; resolves the implemented entry through `PlatformFactory` | override it only for a custom `Platform`; existing overrides compile unchanged |
| `ZeroPlugin.configure(...)` | `protected abstract`; `scan(...)` was required | concrete no-op; the plugin main class package is scanned by default | delete the override unless it adds prefixes, providers, converters or directories |
| `PlatformFactory` | — | new `api.entry` type that the entry interfaces extend | no call-site change for `implements XxxPlatform` users |
| `Platform` implementations | no `selection()` method | `Platform#selection()` is required | a custom platform returns the server-backed `SelectionService`; the three published platforms implement it |

Binary compatibility: the three entry types are interfaces now, so a plugin compiled against `0.5.0`
must be recompiled, and a custom `Platform` implementation must implement `selection()`. The
`PlatformFactory` and the ten selection types are the new public types (83 of the 100 allowed
types).

Additive behaviour: a subclass that overrides `configure(...)` and scans its own package keeps
working; the automatic prefix is de-duplicated, and the automatic scan only reads the plugin JAR.

## 0.7.0 breaking changes

None. `0.7.0` is additive: the signal API adds seven top-level types (`SignalScope`, `Signal`,
`ReadOnlySignal`, `Ref`, `Subscription`, `AsyncSignal`, `AsyncValue`) and the surface is 90 of the
100 allowed types. `ConfigModel.onBound()` and the `AutoCloseable` cleanup of `@PlayerCache` add
behaviour without removing anything; `SignalScope` gains `AutoCloseable` and `closeWithFailures()`,
while `close()` now reports failures and returns `void`. `Zero.close()` additionally disposes
the root signal scope after the container's `@PreDestroy` callbacks; code that does not use the
signal API is unaffected.

## 0.8.0 behavior changes

`0.8.0` is additive. No public type or method was removed or changed; the surface stays at 90 of the
100 allowed types. The following behaviour changes are visible to existing consumers:

| Item | Before | After |
| --- | --- | --- |
| `ZeroBuilder.enable()` | threw `IllegalStateException` when no `scan(...)` was configured | succeeds and starts an idle instance whose services initialize on first use |
| Service creation | every slice was created during activation | a slice is created when a declaration injects it or the plugin first uses it |
| `Zero.config(T)` | only returned a model bound during activation | binds an undiscovered `@ConfigFile` model on the global thread and adds it to `Zero.reload()` |
| First use of `ui()`/`dataStore()` | the accessor returned the already-created service | the first call must be on the global thread (`ZERO-5001`); later calls are caller-safe |
| `Platform` factories | called once during activation (except `runtime()`/`scheduler()`) | called when the port is first needed; a custom platform must support creation after activation |
| Close during first use | no such state | a closeable service that was never created refuses to initialize with `ZERO-5002` once close started |
| Explicit declarations | not available | `builder.command/component/config` install one class, merged by class name with the scan |
| `Zero.builder(JavaPlugin)` | removed in `0.5.0` | reintroduced with new semantics: resolves the `PlatformFactory` the plugin implements; a custom platform still uses the two-argument overload |

When upgrading from `0.7.0`, keep the existing entry signatures and review first use.
Initialize UI and data on the global thread before any worker tries to obtain them.
Repository operations and UI calls retain their own thread requirements. A `ZeroPlugin`
still scans its main package and owns shutdown. See [incremental adoption](../website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md).

## 0.9.0 additions

`0.9.0` is additive for plugin authors; no public type or method is removed. The temporary-listener
API adds two top-level types, `ZeroListener` and `ListenerRegistrar`, and the surface moves from 90
to 92 of the 100 allowed types ([ADR-0020](adr/0020-temporary-listener-api.md)).

| Item | Before | After |
| --- | --- | --- |
| Dynamic per-event listeners | only a component that implements `Listener`, registered during activation | `zero.listener(EventClass)...build().register()`, owned by the instance and removed by `Zero.close()` |
| `Platform` implementations | no per-event registration factory | `Platform#listenerRegistrar()` is required; a custom platform returns a `ListenerRegistrar` (the built-in platforms use `BukkitListenerRegistrar`) |
| Filter or handler failure | no such API | logged and ignored; the listener stays registered, matching the documented listener-exception policy |
| Registration thread | no such API | `register()` requires the global thread (`ZERO-5001`); use after close is `ZERO-5002` |

The execution-context API adds three more top-level types, `ExecutionService`, `Executor` and
`Execution`, and one `Handle#execute` method ([ADR-0021](adr/0021-execution-contexts.md)). The
surface moves from 92 to 95 of the 100 allowed types.

| Item | Before | After |
| --- | --- | --- |
| Region and entity work | `Scheduler` exposed only global and async affinity; Folia callers used the server's schedulers directly | `zero.executors().region(location)` and `zero.executors().entity(entity)` queue on the owning context; `global()` and `async()` keep the existing `Scheduler` behaviour |
| Async result handing | callbacks moved between threads manually with `Scheduler.sync` | `Executor.submit(Supplier)` returns a non-blocking `Execution`; `thenOn(target, action)` returns to the producing or requested context |
| `Platform` implementations | no execution factory | `Platform#execution()` is required; a custom platform returns an `ExecutionService` (the built-in platforms use `BukkitExecutionService`) |
| Handle actions | property access and teleport only | `Handle#execute(Runnable)` resolves on the global thread and queues on the owning entity context (`ZERO-5005` off-thread) |
| Region target missing | no such API | `ZERO-5006`; callbacks that throw are also reported with `ZERO-5006` (or the original `ZeroException` code) |

The two `Platform` methods, `listenerRegistrar()` and `execution()`, are the source incompatibilities
in this release: a custom `Platform` implementation must add both. Plugin code that never uses a
temporary listener or an execution context compiles and behaves unchanged; a plugin that only
depends on the shipped platforms is unaffected.

## 0.9.0 breaking changes

The platform consolidation ships in the same `0.9.0` baseline as the additions above and is the
exception to their additive statement: it removes the entry interfaces and the universal artifact.
Plugin code that used an entry interface must be recompiled.

| Item | Old | New | Migration |
| --- | --- | --- | --- |
| Coordinates | `UltiKits-Zero` (universal) and `UltiKits-Zero-Folia` | `UltiKits-Zero-Paper` for Paper and Folia | change the `artifactId`; one JAR serves both server families |
| Entry | `class MyPlugin extends ZeroPlugin implements UniversalPlatform` (or `PaperPlatform` / `FoliaPlatform`) | `class MyPlugin extends ZeroPlugin` | remove the `implements` clause; `platform()` defaults to `PaperPlatform.create(this)` |
| `ZeroPlugin` package | `com.ultikits.zero.ZeroPlugin` | `com.ultikits.zero.platform.paper.ZeroPlugin` | change the import |
| Platform factories | `PaperPlatform` / `FoliaPlatform` as entry interfaces; `UniversalPlatform` | `final class PaperPlatform` / `FoliaPlatform` with static `create(...)` | `PaperPlatform.create(plugin)` probes Folia at runtime; `FoliaPlatform.create(plugin)` forces the regionized backend for tests and integrators |
| Plain plugin | `class MyPlugin extends JavaPlugin implements UniversalPlatform` with `Zero.builder(this)` | `Zero.builder(this, PaperPlatform.create(this))` | or implement `PlatformFactory` returning `PaperPlatform.create(this)` and keep `Zero.builder(this)` |
| Folia probe | `UniversalPlatforms` in the universal distribution | `PaperPlatforms` in the `paper` module | implementation detail; no consumer change |
| Repository gates | `distribution/universal` Failsafe tests | the non-published `qa` module | build scripts only |

`PlatformFactory` remains in `api.entry`, but only as the custom-platform extension point; the
shipped `ZeroPlugin` base class declares its platform directly. `PaperPlatform.create(plugin,
runtimeBackend)` replaces the removed two-argument constructor for an explicit backend.

## Planned for 1.0

- No public type may be removed without a replacement and one minor of overlap.
- The deprecation ledger is checked against the API index during release review.
- `docs/migration/ultitools.md` is the canonical migration table; update it in the same change as a
  public API move.
