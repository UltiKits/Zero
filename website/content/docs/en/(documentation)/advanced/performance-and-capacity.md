---
title: "Performance and capacity"
description: "The startup, JAR size and main-thread budgets, and the capacity limits of the JSON store."
---

Measure activation, the first request for each service and shutdown separately. A fast startup
can defer substantial work to the first command that opens a data table.

## What the build measures

| Check | Scope |
| --- | --- |
| `PublishArtifactIT` | Each published distribution JAR is at most 1 MiB. This excludes consumer plugin code. |
| `ApiIndexTest` | Public type budget and index consistency. See the [compatibility policy](./compatibility.md). |
| [JMH smoke benchmark](../../development/benchmarks.md) | A small container resolution and close operation with its own documented parameters. |

The [original design](../../development/design-record.md) targets scanning 100 components in under
100 ms. The benchmark covers a different operation. Measure the actual plugin with its own JAR,
configuration files, listeners and representative data before setting a startup budget.

## Where time is spent

| Operation | Cost to watch | Practical choice |
| --- | --- | --- |
| Discovery | Scanning visits JAR entries and loads candidates under matching prefixes. | Use explicit declarations for a few classes. Keep scan prefixes narrow. |
| Activation | Binding declared models, creating components, installing commands and running callbacks happen on the global thread. | Keep constructors and `@PostConstruct` short. Defer independent I/O to a worker. |
| First use | UI registers a listener, messages read catalogs and a new repository parses its entire JSON file. | Initialize the features you expect to need before the first latency-sensitive command. |
| Queries | An initial equality lookup builds a column index. A query without equality scans the table. Sorting precedes windowing. | Filter on a selective equality column. A small page alone does not reduce the initial scan or sort. |
| Saving | Normal saves update memory and queue table snapshots for a single writer. | Measure write volume and table sizes together. Avoid flushing for every row. |
| Transaction | The store snapshots open tables and waits for writes on commit. | Keep the transaction short. Avoid a transaction per tick. |
| Shutdown | All opened tables are written synchronously before the directory lock is released. | Measure shutdown with realistic data and disk speed. |

`@UsageLimit` can reject duplicate in-flight commands. It provides no limit on work scheduled
independently by a handler after it returns.

## JSON storage planning

Use the [JSON capacity guidance](./compatibility.md#6-persistence-and-capacity-json-backend-v1)
as a starting point. Track the number of rows, serialized file size, heap use after first access
and write duration. Indexes, live objects, raw rows and transaction snapshots can occupy more
memory than the file itself. A configuration reload leaves the table in memory.

`dataFlushTimeout` limits how long `flush()` waits for queued writes. The synchronous close path
does not use that deadline. A transaction callback can roll back in memory, but replacing several
JSON files cannot guarantee crash-atomic updates across them. If your workload needs that
guarantee, select a suitable external store or provide a [custom adapter](./spi-and-adapters.md).
Zero currently ships the JSON backend only.

Back up the data directory with the store closed before changing a schema. Test recovery on a
copy, including old rows without newly added columns. If you see `ZERO-3102`, preserve the
quarantined file and investigate the logged cause before resuming writes.

## Item payloads

`Items.encode` stores the server's versioned item bytes in Base64, adding roughly one third
to the binary size before JSON overhead. `Items.encodeAll` preserves inventory order and empty
slots. Use these for server-managed persistence and test a restore on your target server version.

## A repeatable check

1. Capture the startup log's scan duration and registration counts on a clean test server.
2. Repeat with a representative copy of the data folder. Time the first and second execution of
   the same command to separate initialization from steady-state work.
3. Run writes, commit a transaction and stop the server normally. Record flush and shutdown time.
4. Restart and check row counts and representative values. Review the
   [error catalog](../../development/error-codes.md) for storage warnings and failures.
