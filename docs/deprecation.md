# Deprecation and migration ledger

Status: active. Baseline: `0.5.0`.

`0.x` releases are experimental, but a public type is still never removed without a changelog entry
and a replacement. From 1.0, removal requires `@Deprecated(forRemoval = true)`, a replacement API, a
migration row and at least one minor release.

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

## Planned for 1.0

- No public type may be removed without a replacement and one minor of overlap.
- The deprecation ledger is checked against the API index during release review.
- `docs/migration/ultitools.md` is the canonical migration table; update it in the same change as a
  public API move.
