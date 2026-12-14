---
title: "Folia and region scheduling"
description: "Distinguish global scheduling from operations that need the owning entity or region."
---

Folia separates global tasks from work owned by individual regions and entities. Zero exposes that
distinction explicitly through `zero.executors()`: `global()`, `async()`, `region(location)` and
`entity(entity)`. **A global callback does not own every player, inventory or chunk**, and an entity
or region executor owns only that entity or chunk. Audit these operations individually before
declaring Folia support.

## Choose the artifact

Use `UltiKits-Zero-Paper` for Paper and Folia. The same artifact checks for
`io.papermc.paper.threadedregions.RegionizedServer` at runtime and selects the regionized backend
on Folia. Both server families target the same [Paper API baseline](./compatibility.md).

A Folia-ready plugin declares `folia-supported: true` in its descriptor. The artifact does not add
the declaration or audit the plugin's thread safety.

## Choose the execution context

| Work | Zero API | Folia context |
| --- | --- | --- |
| Global tick, signals, reload, repositories, shutdown | `Scheduler.sync`/`runLater`/`runRepeating`, `executors().global()` | Global region thread |
| Blocking I/O | `Scheduler.runAsync*`, `executors().async()` | Async scheduler; tick delays are converted to milliseconds at 50 ms per tick |
| Location or chunk-owned state | `executors().region(location)` | Region owning the captured chunk; does not follow a moving entity |
| Entity or player-owned state | `executors().entity(entity)` | Region owning the entity; follows teleports and retires on removal |
| Explicit result hand-off | `execution.thenOn(...)` | The target entity/region context |

`Executor.execute` always queues; `isCurrent()` reports ownership but does not make the action run
inline. Use a positive initial delay for repeating tasks on Folia. Event and command callbacks keep
their server delivery context unless explicitly scheduled.

## Hand off an event safely

A join listener can record global activity without retaining a live event or player. This example
uses only an immutable UUID in the scheduled work.

```java
@Component
public final class JoinAudit implements Listener {
    private final Scheduler scheduler;
    private final Logger logger;

    public JoinAudit(Scheduler scheduler, Logger logger) {
        this.scheduler = scheduler;
        this.logger = logger;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        scheduler.sync(() -> logger.info("Joined: " + id));
    }
}
```

Keep event decisions such as cancellation in the original callback. Scheduling a later action
cannot change an event already processed by the server.

When the work belongs to a specific player, do not go through the global thread. This listener
runs on the player's region and schedules the update on that same owning context:

```java
@Component
public final class JoinWelcome implements Listener {
    private final ExecutionService executors;
    private final Messages messages;

    public JoinWelcome(ExecutionService executors, Messages messages) {
        this.executors = executors;
        this.messages = messages;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        executors.entity(player).execute(
                () -> messages.send(player, messages.key("shop.welcome")));
    }
}
```

`executors.entity(player)` follows the player across teleports and skips the action if the player
leaves before it runs. `PlayerHandle#execute` is the handle-based equivalent, but resolving the
handle requires the global thread; prefer the live `Player` in a region callback.

## Check these boundaries before deployment

- **Selection.** Live queries and property access check the global thread. That check establishes
  Zero's calling convention only. `PlayerHandle#execute` resolves on the global thread and then
  queues on the entity context; in a region callback with the live `Player`, use
  `executors.entity(player)` directly. A frozen selection still holds live objects.
- **UI and players.** Do not assume `executors().global()` makes inventory changes, teleports or
  world access safe. Use `executors().entity(player)` for player-owned state and
  `executors().region(location)` for chunk-owned state. A region executor does not follow a moving
  entity; switch to the entity executor when the target is an entity.
- **Cross-region work.** A callback on one player's region must not mutate another player's
  inventory, another region's blocks or global state. Express a separate `thenOn` or a new
  executor for each owner.
- **Cleanup.** The player-cache listener purges entries on the quit event's thread. Close resources
  requiring the global thread there only when it is the correct context. Otherwise handle the
  cleanup explicitly with `executors().global()`. Root signal disposal happens during Zero shutdown.
- **Testing.** Exercise players in different regions, movement between regions, quit during queued
  work and disable with outstanding async tasks. The optional
  [Folia smoke script](https://github.com/UltiKits/Zero/blob/main/scripts/folia-smoke.sh) checks for a console success marker.
  A CI run without `FOLIA_DOWNLOAD_URL` skips the server step. Even a successful console check
  leaves player and region interactions untested.

Read [runtime and threading](../core-concepts/runtime-and-threading.md) for the shared scheduler contract.
