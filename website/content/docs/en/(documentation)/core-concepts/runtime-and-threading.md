---
title: "Runtime and threading"
description: "Server-thread work, Folia regions, asynchronous commands and the scheduler contract."
---

Choose the execution context for each operation. The ability to obtain a service from a worker
thread says nothing about the methods you can call on that service.

| Affinity | Meaning | Examples |
| --- | --- | --- |
| `GLOBAL` | Main thread on Paper, global tick thread on Folia | Binding models, querying repositories, evaluating a live selection, writing signals, closing Zero |
| `ASYNC` | Worker thread | An `@Async` command body, a signal loader, the JSON writer |
| `CALLER` | Safe on the calling thread | Constructing `Ticks`, `Text` or `Query`, submitting work to the scheduler |

Thread checks exist for specific operations. Expect `ZERO-5001` for off-thread reload or close,
`ZERO-5005` for live selections and `ZERO-4202` for signal mutation. Some operations rely entirely
on the caller to respect the contract.

## Move values between threads

On Paper, capture the data you need on the main thread. Hand the worker immutable values and
schedule any server updates back on the main thread. This method takes a file path in a writable
directory and a logger owned by the plugin.

```java
void exportOnline(Zero zero, Path file, Logger logger) {
    Scheduler scheduler = zero.scheduler();
    List<String> names = zero.selection().onlinePlayers().toList().stream()
            .map(Player::getName)
            .toList();
    scheduler.runAsync(() -> {
        try {
            Files.write(file, names);
            scheduler.sync(() -> logger.info("Exported " + names.size() + " names"));
        } catch (IOException failure) {
            logger.log(Level.WARNING, "Could not write " + file, failure);
        }
    });
}
```

A selection's `snapshot()` freezes membership. It still points to live players, entities or
chunks. Copy names, UUIDs or other immutable values before using them on a worker. A repository's
`findAll()` also returns live entities in an immutable list. Keep **all** repository access,
including reads and transactions, on the global thread.

## Scheduling

| Method | Execution | Repeats |
| --- | --- | --- |
| `sync(action)` | Global, as soon as the scheduler can run it | No |
| `runLater(delay, action)` | Global | No |
| `runRepeating(delay, period, action)` | Global | Yes |
| `runAsync(action)` | Worker | No |
| `runAsyncRepeating(delay, period, action)` | Worker | Yes |

Each call returns a `TaskHandle`. The scheduler queues `sync` and returns immediately. A repeating
action receives its own handle and can cancel itself. Use `Ticks.of(20)`, `Ticks.ofSeconds(1)`
or `Ticks.of(Duration.ofSeconds(1))` for a nominal second. Periods must be positive. Server lag can
extend elapsed wall time.

```java
scheduler.runRepeating(Ticks.of(20), Ticks.of(20), task -> {
    if (queue.isEmpty()) {
        task.cancel();
        return;
    }
    queue.remove().run();
});
```

In this example `queue` is a global-thread `Queue<Runnable>`. For a component method,
`@Scheduled` uses global execution by default. `async = true` selects worker execution.
`periodKey` and `delayKey` refer to tick providers registered with
`ZeroBuilder.scheduleTicks`. Reload restarts tasks with those keys. See [scheduling](../guides/scheduling.md).

## Execution contexts

`zero.executors()` makes the context explicit instead of making every operation look like it runs on
one thread. The same code works on Paper and Folia.

| Intent | Executor | Paper | Folia |
| --- | --- | --- | --- |
| Global tick or global state | `global()` | main thread | global region thread |
| Blocking I/O | `async()` | async pool | async pool |
| Chunk or location-owned state | `region(location)` | main thread | region owning the captured chunk |
| Entity or player-owned state | `entity(entity)` | main thread | region owning the entity, following teleports |

`Executor.execute` always queues; it never runs inline, even when `isCurrent()` is true.
`isCurrent()` is an ownership query, not permission to skip the queue. There is deliberately no
`main()` executor and no blocking `join()`: Folia has no single main thread, and blocking the global
thread can deadlock.

```java
zero.executors().async(() -> database.loadPlayer(playerId))
        .thenOn(player, data -> player.sendMessage("Loaded " + data.name()))
        .onError(failure -> zero.logger().log(Level.WARNING, "Load failed", failure));
```

The supplier runs on a worker and must not touch live server state. `thenOn(player, ...)` delivers
on the player's context. A removed entity or absent handle is skipped. An entity or region executor
grants ownership of that entity or chunk only; other regions, global configuration, repositories,
signals and cross-entity state keep their own contracts. See
[execution contexts](../../api-reference/execution.mdx) for the full contract.

## Calls that initialize services

- The first call that opens the UI, data store or an undeclared configuration requires `GLOBAL`.
  Configuration binds and initial table reads can perform file I/O there.
- `messages()`, `items()`, `selection()`, `signals()` and `executors()` can initialize on the caller.
  Rendering for a live audience or mutating state can still require server access.
- A state signal or `AsyncSignal` permits a snapshot read from a worker. Computed reads, writes,
  effects, refresh and scope disposal run on the global thread. Publish immutable values.
- `@Async` moves a command body after argument binding. A typed `Player` argument still represents
  live state. Capture values before dispatch or perform the operation on the appropriate server
  thread.

## Folia and shutdown

On Folia, global execution alone cannot grant access to a player's inventory or a chunk owned by a
region. Use `executors().entity(player)` or `executors().region(location)` for that ownership, and
check [Folia and region scheduling](../advanced/folia-and-regions.md) before adapting Paper
callbacks.

Closing a `Zero` instance cancels its scheduled tasks and its execution-context tasks and rejects
new submissions with `ZERO-5002`. A worker already running can finish after cancellation. Design
long-running work to tolerate shutdown and avoid waiting for the global thread from code that blocks
that thread.
