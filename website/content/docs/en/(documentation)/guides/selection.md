---
title: "Selection"
description: "Live and snapshot selections over players, entities and chunks, with deterministic order."
---

`zero.selection()` is a small query language over the server: online players, loaded entities and
loaded chunks. A selection is lazy. You describe filters and limits, then choose a terminal
operation that executes the query. The API also gives you UUID-backed **handles** for one player or
entity, so a value you keep around survives a reconnect.

This guide starts with a nearby broadcast, then explains live versus snapshot results, ordering,
handles, threads and the performance traps. It assumes you have written `for (Player p :
Bukkit.getOnlinePlayers())` and checked `distanceSquared` by hand.

## 1. The mental model

A selection is a **pipeline**, not a list:

```text
factory query → filter → limit → terminal operation
```

- `playersNear(...)` returns a **live** selection: a deferred query.
- `filter(...)` and `limit(...)` append stages. They do not run anything.
- `forEach`, `toList`, `count` and `exists` execute the pipeline.
- `snapshot()` freezes the membership; `first()` freezes zero or one element.

Because the query is deferred, a live selection sees the server **at the moment of execution**, not
when you created it. That is usually what you want for "everyone near the arena now"; it is the wrong
tool when a result must be handed to another thread or kept after the player moves.

## 2. A nearby broadcast

```java
SelectionService selection = zero.selection();

selection.playersNear(spawn, 10)
        .filter(player -> !player.equals(sender))
        .filter(player -> player.hasPermission("ultishop.notify"))
        .forEach(player -> player.sendMessage("Shop restocked!"));
```

`playersNear` sorts by distance; equal distances break ties by UUID, so the order is deterministic.
The two filters run in call order, on the live result.

## 3. Factories and their order

| Factory | Returns | Result order | Notes |
| --- | --- | --- | --- |
| `onlinePlayers()` | `LiveSelection<Player>` | name (case-insensitive), then UUID | Includes every online player |
| `playersNear(location, radius)` | `LiveSelection<Player>` | nearest first, ties by UUID | Radius is in blocks; `0` is the anchor itself |
| `playersWithPermission(node)` | `LiveSelection<Player>` | name, then UUID | Checks the permission once per execution |
| `entitiesNear(location, radius)` | `LiveSelection<Entity>` | nearest first, ties by UUID | Includes players |
| `entitiesOfType(type)` | `LiveSelection<Entity>` | UUID | All worlds |
| `entitiesInWorld(world)` | `LiveSelection<Entity>` | UUID | Loaded entities only |
| `loadedChunksNear(location, radius)` | `LiveSelection<Chunk>` | squared distance, then X and Z | Never loads a chunk |
| `player(uuid)` | `PlayerHandle` | — | Live handle |
| `entity(uuid)` | `EntityHandle` | — | Live handle |

Factories may be called from any thread. Terminal operations on a live selection may not.

Argument rules: a null location, world, permission, type or UUID throws `NullPointerException`; a
negative or non-finite radius throws `IllegalArgumentException`. The query captures the world reference and
coordinates at creation. Later changes to the `Location` do not move the anchor. Player and
entity queries measure a sphere in blocks. Chunk radius counts chunks along each axis, so
`loadedChunksNear(anchor, 1)` can include the entire 3 × 3 square.

## 4. Stages run in call order

`filter` and `limit` are not commutative:

```java
// First five online players, then the VIPs among them.
selection.onlinePlayers().limit(5).filter(this::isVip).toList();

// All VIPs, then the first five.
selection.onlinePlayers().filter(this::isVip).limit(5).toList();
```

`limit(0)` is legal and yields nothing. A negative limit throws `IllegalArgumentException`. A filter
predicate that throws propagates the exception; partially applied side effects are not rolled back.
Keep predicates side-effect free.

## 5. Live versus snapshot

```java
LiveSelection<Player> nearby = selection.playersNear(arena, 20);

SnapshotSelection<Player> participants = nearby.snapshot();  // frozen membership
List<UUID> ids = participants.toList().stream().map(Player::getUniqueId).toList();

liveCheck(nearby);   // may see a different set
```

- `snapshot()` captures the current membership. Later joins, quits, moves and world changes do not
  change it.
- `first()` captures zero or one element as a `SingleSelection`.
- Element references are not copies: a captured `Player` is still the live player. Membership and
  references are frozen; the player's state is not.
- `snapshot()` and `first()` on a live selection execute the query immediately and therefore require
  the global thread.
- Snapshot membership can be read from any thread. Access to a captured object still follows
  the server’s thread rules.

Use a snapshot when the result crosses a thread boundary, when you iterate and mutate the world, or
when you need a stable count for a page. Use a live selection when the operation should act on "who
is here now".

## 6. Handles: one object over time

A handle is a live reference by identifier:

```java
PlayerHandle handle = selection.player(uuid);

if (handle.isPresent()) {
    String name = handle.name().get();
    double health = handle.health().get();
    zero.logger().info(name + " has " + health + " health.");
}
```

Unlike a `Player` reference, a handle resolves the player on every call. A player who disconnects and
reconnects is visible through the same handle; while offline it is **absent**.

| Member | Meaning |
| --- | --- |
| `isPresent()` | The object currently exists |
| `toOptional()` | The current object, or empty |
| `ifPresent(action)` | Runs the action only when present |
| `uuid()` | Stable identifier; any thread |
| `name()`, `health()`, `location()` | Live property views |
| `teleport(destination)` | Action on the current player |
| `execute(action)` | Resolves on the global thread, then queues on the owning entity context |
| `EntityHandle.isValid()`, `remove()`, `type()` | Entity-specific |

Absence rules:

- `isPresent()`, `toOptional()` and `ifPresent(...)` never throw for absence.
- `get()`, `set` and actions on absent targets throw `NoSuchElementException`.
- Obtaining an accessor never resolves the target and never throws.
- `PlayerHandle.health().set(NaN)` is rejected before Bukkit is touched; range validation is
  delegated to `Player#setHealth`.

Use a handle when you store a target for later: an arena participant, a mail recipient, a shop
owner. Use the object directly when the operation is immediate and the player must already be
online.

`execute` is the handle-based way to return to the object's context. It requires the global thread
because resolving the handle reads server state; the action itself runs on the entity's context:

```java
PlayerHandle handle = selection.player(uuid);
handle.execute(() -> handle.health().set(20));
```

For a Folia region callback that already holds the live `Player`, prefer
`zero.executors().entity(player).execute(...)`; it avoids the global resolution step and does not
throw `ZERO-5005`.

## 7. Threading

| Operation | Thread |
| --- | --- |
| Factory calls | Any |
| `filter` / `limit` | Any (no query) |
| Terminal operations on a live selection | Global |
| `snapshot()` / `first()` on a live selection | Global |
| Read on a snapshot or single selection | Any |
| Handle presence, resolution, actions, properties | Global |
| Handle `uuid()` and obtaining an accessor | Any |

An off-thread violation throws `ZeroException` with `ZERO-5005`. On Folia the handle contract is the
global thread, not REGION or ENTITY affinity. `execute` resolves on the global thread and then queues
on the entity context; for regional work that already holds the live entity, use
`zero.executors().entity(entity)` instead.

Freeze membership on the global thread. Copy identifiers **before** handing work to a worker.
A snapshot retains the original player objects, so passing it into an asynchronous report
does not make calls on those objects safe.

```java
SnapshotSelection<Player> captured = selection.playersNear(arena, 16).snapshot();
List<UUID> participantIds = captured.toList().stream().map(Player::getUniqueId).toList();
zero.scheduler().runAsync(() -> report(participantIds));
```

Evaluating `snapshot()` *inside* the worker on a live selection throws `ZERO-5005`.

## 8. Performance

- A live selection is re-evaluated on **every** terminal operation. `count()` then `toList()` runs the
  query twice; snapshot once and reuse.
- `toList()` copies the result. Do not call it inside a loop over players.
- Equality filters are cheap; a permission check walks the permission system per element. Filter by
  distance first, then permission.
- `limit` can reduce the number of downstream predicate calls. The underlying query still
  gathers and orders its candidates before the stages run.
- `loadedChunksNear` never loads chunks; a radius that reaches unloaded terrain simply does not
  include it.
- `entitiesNear` includes players; filter them out if you only want mobs.
- A handle property read resolves the object each time. Read a value once into a local variable when
  you use it repeatedly in the same tick.

## 9. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| `ZERO-5005` | Terminal operation off the global thread | Move it to the main thread or snapshot first |
| Selection sees stale players | You kept a `List<Player>` from an old result | Keep a live selection or take a fresh snapshot |
| Player reconnected but code still points at the old object | You stored a `Player` reference | Store a `PlayerHandle` |
| `NoSuchElementException` | You read a property on an absent handle | Check `isPresent()` or use `ifPresent` |
| Wrong subset | `limit` before `filter` | Decide the order deliberately |
| Chunk query misses terrain | The chunk is not loaded | Load it first or use a larger radius after loading |
| Duplicate work | `forEach` then `count` on the same live selection | Snapshot once |

## 10. How to verify it

1. Broadcast to players near a location; move one out of range and run it again.
2. Filter by permission and confirm unprivileged players receive nothing.
3. Compare `limit().filter()` with `filter().limit()`.
4. Take a snapshot, move a player, and confirm the snapshot membership did not change.
5. Store a `PlayerHandle`, disconnect and reconnect, and confirm the same handle resolves the player.
6. Call a live terminal operation from an async task; expect `ZERO-5005`.
7. On Folia, repeat step 6 from a region callback; still `ZERO-5005` unless you hopped to the global
   thread.

For unit tests, test the business rule against a plain list, or inject a fake `SelectionService`
that returns a snapshot. The real ordering and permission behaviour is covered by the platform tests;
your tests should cover what your plugin does with the result.

## 11. Next

- [Reactive state](./signals.md) — update a view when the selected set changes.
- [Scheduling](./scheduling.md) — run the query on a timer or after an event.
- [Selection API reference](../../api-reference/selection.mdx) — every method and property.
