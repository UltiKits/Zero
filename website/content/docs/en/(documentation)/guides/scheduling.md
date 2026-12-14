---
title: "Scheduling and listeners"
description: "Choose the right thread, schedule repeating work, reload timings and release player state."
---

Minecraft is tick-driven and single-threaded on Paper, and region-threaded on Folia. Every task you
schedule has two properties: **when** it runs (ticks) and **where** it runs (the global thread or an
async thread). Getting those two right is most of the difference between a reliable plugin and one
that corrupts state under load.

This guide covers `Scheduler`, `@Scheduled`, listener components and `@PlayerCache`, and explains
which work belongs on which thread. It assumes you have used `BukkitRunnable` or
`Bukkit.getScheduler().runTaskLater(...)`.

## 1. Ticks and threads

- At the target 20 TPS, one tick lasts 50 ms. Under load a tick-based delay can take longer.
- The **global thread** is Paper's main thread and Folia's global region thread. On Paper, use it for live
  world state, inventory, UI, selection and signal writes. On Folia, check ownership separately.
- An **async thread** is a pool thread. It may block on I/O but must not touch live server state.
- A `Ticks` value is a duration: `Ticks.of(20)`, `Ticks.ofSeconds(1.5)`, `Ticks.of(Duration.ofMinutes(1))`.
  Negative values are rejected.

## 2. The scheduler

```java
Scheduler scheduler = zero.scheduler();

scheduler.sync(() -> player.sendMessage("Scheduled on the global thread."));
scheduler.runLater(Ticks.ofSeconds(2), () -> player.sendMessage("2s"));
scheduler.runRepeating(Ticks.of(20), Ticks.of(20), task -> {
    if (shop.isFull()) {
        task.cancel();
    } else {
        shop.restock();
    }
});
scheduler.runAsync(() -> exportOrders());
scheduler.runAsyncRepeating(Ticks.zero(), Ticks.ofSeconds(30), task -> refreshCache());
```

| Method | Thread | Repeats |
| --- | --- | --- |
| `sync(Runnable)` | global, scheduled as soon as possible | no |
| `runLater(Ticks delay, Runnable)` | global | no |
| `runRepeating(Ticks delay, Ticks period, Consumer<TaskHandle>)` | global | yes |
| `runAsync(Runnable)` | async | no |
| `runAsyncRepeating(Ticks delay, Ticks period, Consumer<TaskHandle>)` | async | yes |

A repeating period must be positive; zero or negative is rejected. A repeating action receives its
own `TaskHandle` so it can stop itself. `cancel()` is idempotent; `isCancelled()` reports the state.

Every task is owned by the `Zero` instance that created it. `zero.close()` cancels all of them; you
do not keep a list of Bukkit task ids.

## 3. Repeating work without leaks

For a Paper action bar, inject `Scheduler` and `Messages`. Stop the task when the player leaves.

```java
public void start(Player player) {
    scheduler.runRepeating(Ticks.zero(), Ticks.of(20), task -> {
        if (!player.isOnline()) {
            task.cancel();
            return;
        }
        messages.sendActionBar(player, Text.plain("Coins: " + wallet.balance(player)));
    });
}
```

Rules that prevent most leaks:

- Cancel when the reason for the task is gone (menu closed, player offline, arena ended).
- Do not capture a `Menu`/`Button` you are not using; capture ids and look them up.
- Prefer a component field for per-session state and clear it in `onClose`/`@PreDestroy`.
- The built-in scheduler logs a repeating action’s `RuntimeException` and keeps the task running.
  Handle expected failures in the action and cancel it when recovery is impossible.

## 4. Async work and the hop back

```java
@Subcommand("export")
@Async
public void export(CommandSender sender) {
    Path file = writeCsv();                       // blocks; no server state
    scheduler.sync(() -> sender.sendMessage("Wrote " + file));
}
```

The same pattern applies outside commands:

```java
scheduler.runAsync(() -> {
    List<Order> loaded = loadLargeFile();         // safe
    scheduler.sync(() -> orders.saveAll(loaded)); // repository writes on the global thread
});
```

`ExecutionService` expresses the hop as data rather than nested closures. `thenOn` selects the
target context explicitly, so it works the same way on Paper and Folia:

```java
ExecutionService executors = zero.executors();

executors.async(() -> loadLargeFile())
        .thenOn(executors.global(), loaded -> orders.saveAll(loaded))
        .onError(failure -> zero.logger().log(Level.WARNING, "Import failed", failure));

executors.async(() -> database.loadProfile(player.getUniqueId()))
        .thenOn(player, profile -> player.sendMessage("Level: " + profile.level()));
```

The second chain returns to the player's context, which is the main thread on Paper and the owning
region on Folia. `onError` runs on the producing context; hop explicitly if it needs to touch the
player. `Scheduler` remains the right tool for fire-and-forget ticks and repeating work.
`Executor.execute` always queues and never runs inline.

Keep live players, world state, UI calls, repository access, live selection evaluation and signal
writes off the worker thread. State signals allow snapshot reads on a worker. For a list of
players or orders, copy the fields you need before starting an export. Do not hand mutable server
objects to a worker. Repository writes belong on `executors.global()`, not on a player's region.

## 5. `@Scheduled` on components

A component can declare a no-argument method annotated with `@Scheduled`:

```java
@Component
public final class Restock {
    private final ShopService shop;

    public Restock(ShopService shop) {
        this.shop = shop;
    }

    @Scheduled(delay = 20, period = 200)
    void restock() {
        shop.restock();
    }
}
```

| Element | Meaning |
| --- | --- |
| `period` | Literal period in ticks |
| `periodKey` | Provider key resolved through `ZeroBuilder.scheduleTicks` |
| `delay` | Literal initial delay in ticks |
| `delayKey` | Provider key for the delay |
| `async` | Run on an async thread instead of the global thread |

Exactly one of `period`/`periodKey` is required. `delay` and `delayKey` cannot both be set. The method
should take no arguments; a parameterised method fails when the scheduler invokes it. Private methods
are fine. A static method is not a component method; avoid it.

### Configuration-bound timing

```java
@Override
protected void configure(ZeroBuilder builder) {
    builder.scheduleTicks("shop.restock-ticks", zero -> zero.config(ShopConfig.class).restockTicks());
}
```

```java
@Scheduled(periodKey = "shop.restock-ticks")
void restock() { ... }
```

Add a `restockTicks()` getter to your config that returns a positive integer. The provider
receives the active `Zero` instance and runs at startup and on **`zero.reload()`**.
The latter restarts a key-bound task from phase zero. If its provider fails on reload, the
previous schedule stays active and the `ReloadReport` records the problem. Calling
`config.reload()` alone does not reschedule tasks.

Tasks with neither a `periodKey` nor a `delayKey` keep their existing schedule.

### Scheduled method failures

The scheduler logs `scheduled method failed` and keeps the task running. A failure does not stop the
component or the plugin. Catch expected failures inside the method and log a domain-specific message;
do not let an exception become a silent repeat every 20 ticks.

## 6. Listeners are components

Any component that implements a Bukkit listener interface is registered automatically:

```java
@Component
public final class JoinListener implements Listener {
    private final Messages messages;
    private final Scheduler scheduler;

    public JoinListener(Messages messages, Scheduler scheduler) {
        this.messages = messages;
        this.scheduler = scheduler;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        scheduler.runLater(Ticks.ofSeconds(1), () -> {
            if (player.isOnline()) {
                messages.send(player, messages.key("shop.welcome"));
            }
        });
    }
}
```

- No `Bukkit.getPluginManager().registerEvents(...)` call; the container registers the instance and
  unregisters it on close.
- Constructor injection works for listeners like any other component.
- Use event priorities as usual; the library does not change their order.
- A listener that throws is logged by the event system; keep handlers small and defensive.

### Temporary listeners

A component listener lives as long as the plugin. When you need the **next** matching event, build a
temporary listener instead of adding state to a component:

```java
ZeroListener listener = zero.listener(PlayerInteractEvent.class)
        .ignoreCancelled(true)
        .filter(event -> event.getPlayer().equals(target)
                && event.getAction() == Action.RIGHT_CLICK_BLOCK)
        .expiresAfter(Ticks.ofSeconds(30))
        .eventHandler(event -> {
            target.sendMessage(Component.text("Block selected."));
            return true; // unregister after this event
        })
        .build();
listener.register();
```

- `zero.listener(...)` returns a builder; `build()` creates the handle and `register()` installs it.
  `listen(handler)` does both in one call.
- The filter runs first. A rejected event leaves the listener registered.
- Return `true` from the handler to remove the listener after that event; return `false` to keep
  listening.
- `priority` and `ignoreCancelled` map to the Bukkit concepts. An event skipped by
  `ignoreCancelled` does not count as handled.
- `expiresAfter(Ticks)` removes the listener when the deadline passes without a handled event.
- `register()` must run on the global thread (`ZERO-5001`). `unregister()` and `isRegistered()` are
  safe from any thread. The filter and handler run on the event thread, which is asynchronous for
  asynchronous events.
- A filter or handler that throws is logged and ignored; the listener stays registered.
- `zero.close()` removes every listener that is still registered. Use after close reports
  `ZERO-5002`.
- The listener is not a component: it is not injected and it owns no fields. Keep long-lived state
  in a component.

## 7. `@PlayerCache`

A per-player map that must not grow forever:

```java
@Component
public final class Sessions {
    @PlayerCache
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public Session of(Player player) {
        return sessions.computeIfAbsent(player.getUniqueId(), id -> new Session());
    }
}
```

Supported shapes:

- `Map<UUID, ?>` — remove the quitting player's entry;
- `Set<UUID>` — remove the UUID;
- `Map<?, UUID>` — remove every entry whose value is that UUID.

Use an initialized, mutable, non-static field without `@Autowired`. Keep the same collection
reference for the whole component lifetime. If the removed value (or
key) is `AutoCloseable`, it is closed after removal; a failing close is logged and does not stop the
other entries. `Map<UUID, SignalScope>` is the intended pattern for per-player reactive state.

`@PlayerCache` is memory-only. Persisting player data is the data slice's job, not the annotation's.

## 8. Folia

The public `Scheduler` maps to Folia's global region scheduler for `sync`/`runLater`/`runRepeating`
and to the async scheduler for `runAsync*`. `zero.executors()` adds the region and entity contexts:
`region(location)` owns a captured chunk and `entity(entity)` follows one entity. `global()` is the
global region thread, which does not own arbitrary players, chunks or inventories.

Event handlers may run on a region thread. A `sync` call reaches the global region; use it for
global work such as updating a shared signal with no region-bound effects. For player or world
operations, use `executors.entity(player)` or `executors.region(location)`, and review
[Folia and regions](../advanced/folia-and-regions.md) before using the Paper examples. An entity
executor grants that entity's region only; it does not make global state or another player's
inventory safe.

## 9. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| `IllegalArgumentException` scheduling | Negative delay or non-positive repeating period | Use a positive `Ticks` |
| `ZERO-4103` on a scheduled method | Invalid timing declaration or provider | Supply one positive period or a registered `periodKey` |
| Task runs after the arena ended | No cancellation condition | Cancel on the end event or when the player leaves |
| `ConcurrentModificationException` | Iterating a live collection while a task mutates it | Snapshot the collection before iterating |
| Work runs on the wrong thread | Used `runAsync` for world state | Return with `thenOn(executors.entity(player), ...)` or `thenOn(executors.global(), ...)`; do not assume every player shares the global thread on Folia |
| Reload changes nothing | Used a literal `period` | Use `periodKey` |
| Player state leaks after quit | A plain map instead of `@PlayerCache` | Use `@PlayerCache` or remove on quit |
| A temporary listener never stops | The handler returns `false` for every event | Return `true` after the matching event, call `unregister()` or add `expiresAfter(...)` |

## 10. How to verify it

1. Schedule a one-shot task and check it runs once on the main thread.
2. Schedule a repeating task, cancel it from inside, and confirm it stops.
3. Throw a `RuntimeException` in a repeating action in a test and confirm a later tick still runs.
4. Use a fake runtime to record thread affinity during worker execution and `sync` delivery.
5. Change a configured period, call `zero.reload()` and confirm the new interval applies.
6. Join and quit with `@PlayerCache`; the entry must disappear and an `AutoCloseable` value must be
   closed.
7. On Folia, distinguish global scheduler callbacks from region-bound event handlers.
8. Build a temporary listener, fire the event twice and confirm the handler ran once. Close the
   instance and confirm the listener no longer runs.
9. Submit on `executors().async()`, then `thenOn(player, ...)`; confirm the callback runs on the
   player's context. Remove the player before completion and confirm the callback is skipped.
10. Submit on `executors().region(location)` after unloading the world and expect `ZERO-5006`.
    Close the instance and confirm a later submission fails with `ZERO-5002`.

## 11. Next

- [Reactive state](./signals.md) — state that updates a menu on change.
- [Data](./data.md) — async persistence behind a task.
- [Runtime API reference](../../api-reference/runtime.mdx) — scheduler, ticks and annotations.
