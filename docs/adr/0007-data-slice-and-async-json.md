# ADR-0007: The data slice lives in kernel and platform, with an async JSON writer

> English summary: Data contracts belong to `kernel.data`; the JSON backend belongs to
> `platform.data.json.internal`; the store owns an asynchronous single writer and flushes on close.

- 状态：accepted
- 日期：2026-12-08
- 决策者：architecture owner / data owner
- 关联：`docs/ultikits-zero-design.md` §3.5、§5.8；`ARCH-Z02`、`ARCH-Z09`、`ARCH-Z20`

## 背景

`0.1.0` shipped the JSON store inside `game.data`. That put file I/O, JSON parsing and reflective
field access in the layer that is supposed to hold only plugin-author contracts, left `kernel.data`
and `platform.data` empty, and made the JDBC v1.1 plan impossible without another rewrite.

## 决策

1. `kernel.data` owns `DataStore`, `Entity<ID>`, `Repository<T, ID>`, `Query`, `Page`, `Table` and
   `Column`.
2. `platform.data.json.internal` owns `JsonDataStore`, `JsonRepository`, `EntityMetadata` and `Json`.
3. Tables open lazily through `Zero.data(Class)`; the composition root opens the store before
   components and closes it after component `@PreDestroy`.
4. Writes mutate memory first and are persisted by a single asynchronous writer. `flush()` waits for
   the writer; `close()` flushes synchronously with a five-second default timeout and writes
   `fsync` + atomic rename.
5. The table file is `{version, table, rows}`; legacy bare arrays are upgraded on the next write.
   A corrupt file is quarantined and the table starts empty.
6. A data directory is exclusive per live store (`ZERO-3106`).

## 后果

- 正面：the layer/slice map matches the design; `platform.data` is testable without Bukkit; JDBC can
  implement the same `DataStore` port.
- 负面：`0.2.0` is a breaking package move; callers construct the store through `Zero`, not
  `new DataStore(...)`.
- 负面：writes are eventually consistent; callers that need durability call `flush()`.
- 负面：the asynchronous writer is backed by the Paper scheduler, so close ordering must keep the
  scheduler alive until the store flushes.

## 替代方案

- Keep the store in `game` and record a debt row: rejected because it preserves the exact layer
  erosion the project exists to prevent.
- A dedicated writer thread: rejected because the source rules ban bare threads/executors; the
  scheduler port provides the same single-writer discipline.

## 复核日期

2027-06-30（与 JDBC v1.1 评估同步）
