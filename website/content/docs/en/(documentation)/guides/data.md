---
title: "Data"
description: "Declare entities, query and page them, commit transactions and understand the JSON store limits."
---

Use the built-in JSON store for data that fits in memory, such as homes, shop orders or
wallets. This guide defines two tables and records an order and a debit in one transaction.

## 1. Choose where the work runs

- Open tables, read and write entities, query and run transaction callbacks on the **global
  thread**. Opening a table reads and parses its entire file synchronously.
- A normal `save` updates memory immediately. One background writer persists dirty tables.
  Avoid assuming that a returned entity is already on disk.
- `flush()` and transaction commit wait for the writer. Shutdown synchronously rewrites every
  open table. Account for this work when sizing a table or deciding how often to commit.
- Use one store per directory. A second live store fails with `ZERO-3106`.

The examples use the data contracts from `com.ultikits.zero.kernel.data`. Place each public
class in its own file in the plugin package.

## 2. Declare an entity

```java
import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

@Table("orders")
public final class Order extends Entity<String> {

    @Column("player_id")
    private String playerId;

    @Column("item")
    private String item;

    @Column("amount")
    private int amount;

    @Column(value = "reference", unique = true)
    private String reference;

    public Order() {
    }

    public Order(String playerId, String item, int amount, String reference) {
        this.playerId = playerId;
        this.item = item;
        this.amount = amount;
        this.reference = reference;
    }
}
```

Rules the metadata checks before the table opens:

- the class is public and concrete;
- it has a public no-argument constructor (the reader needs one);
- it extends `Entity<String>` or `Entity<Long>`; no other id type is supported;
- `@Table` matches `[a-z0-9_]+`;
- every `@Column` field is non-static, non-transient and has a supported type;
- no column is named `id` — the identifier is implicit.

Supported column types: `String`, `boolean`/`Boolean`, `int`/`Integer`, `long`/`Long`,
`double`/`Double`, `float`/`Float`, `UUID`, `List` and enums. Use `List<String>` because the adapter converts elements to
strings on disk. Flatten nested objects into scalar fields.

### Identifiers

| `Entity<ID>` | When the id is absent on save |
| --- | --- |
| `Entity<String>` | The store assigns a random UUID string |
| `Entity<Long>` | The store assigns the highest existing id + 1 |

If you set the id yourself, `save` keeps it. That is how you import existing rows or create a stable
key such as a player UUID.

## 3. Open a repository

```java
Repository<Order, String> orders = zero.data(Order.class);
```

The first call opens the table, loads its file and registers it with the store. The same instance is
returned on later calls. Injecting the repository by type is not supported, because the table is
opened on demand. Inject `Zero` and call `zero.data(...)` or inject `DataStore` and use
`store.repository(...)`.

The file is `plugins/UltiShop/data/orders.json`:

```json
{
  "version": 1,
  "table": "orders",
  "rows": [
    { "id": "8f14…", "player_id": "…", "item": "DIAMOND", "amount": 3, "reference": "A-1" }
  ]
}
```

The format is an implementation detail; do not parse it with another tool and do not edit it while
the server is running.

## 4. The repository

```java
Order order = orders.save(new Order(playerId, "DIAMOND", 3, "A-1"));

Optional<Order> found = orders.find(order.id());
List<Order> all = orders.findAll();
long total = orders.count();

boolean removed = orders.delete(order.id());
```

| Method | Returns | Notes |
| --- | --- | --- |
| `find(id)` | `Optional<T>` | Identity lookup |
| `findAll()` | `List<T>` | Unmodifiable list of live entities |
| `save(entity)` | `T` | Assigns an id if absent; returns the stored instance |
| `delete(id)` | `boolean` | False when absent |
| `query(query)` | `List<T>` | Applies conditions, ordering and window |
| `page(query, index, size)` | `Page<T>` | Pages inside the query window; index is zero-based |
| `page(index, size)` | `Page<T>` | Pages all rows |
| `count()` / `count(query)` | `long` | `count(query)` ignores offset/limit |
| `exists(id)` / `exists(query)` | `boolean` | Query form counts matches regardless of the window |
| `findFirst(query)` | `Optional<T>` | Honors ordering |
| `saveAll(entities)` | `List<T>` | Calls `save` for each entity |
| `deleteAll(query)` / `deleteAll()` | `int` | Returns the removed count |

A lookup returns a **live entity**. Mutating its fields changes the stored object even before a
save and can leave an index referring to the old value. Build a replacement with the same ID and
save it. When a worker needs a report, copy only the required immutable values on the global thread.

## 5. Queries

`Query` is immutable and describes conditions, ordering and a window. The store filters, sorts, then
applies offset and limit regardless of builder call order.

```java
Query query = Query.where("player_id", playerId)
        .and("amount", Query.Op.GREATER_OR_EQUAL, 2)
        .orderByDesc("amount")
        .limit(10);
```

| Op | Meaning |
| --- | --- |
| `EQUAL` / `NOT_EQUAL` | Equality |
| `GREATER`, `GREATER_OR_EQUAL`, `LESS`, `LESS_OR_EQUAL` | Numeric comparison |
| `IN` | The column value is in a nonempty collection with no null elements |
| `LIKE` | Case-insensitive string match with `%` and `_` |

```java
Query.where("item", Query.Op.IN, List.of("DIAMOND", "EMERALD"));
Query.where("item", Query.Op.LIKE, "DIA%");
```

- The first equality condition selects candidates using an index built on first use. Queries
  without an equality condition scan the table.
- `limit` and `offset` apply after filtering and ordering.
- `count(query)` counts the filter result, not the window.
- `page(query, index, size)` pages inside the window produced by `query`.
- There is no join. Two tables are two repositories and a transaction.

## 6. Indexes and constraints

A player can place many orders. Each order should have a unique reference.

```java
@Column("player_id")
private String playerId;

@Column(value = "reference", unique = true)
private String reference;
```

The JSON backend builds an equality index lazily for **any** column queried by equality.
No annotation is needed to index `player_id`. Setting `key = true` would make it unique
and reject that player's second order.

- At most one column can set `key = true`. It implies uniqueness for non-null values.
- Several columns may set `unique = true`. Each is checked independently on save.
- A duplicate non-null value on a different ID throws `IllegalArgumentException`. Keep
  the prior row untouched until the replacement passes the check.

## 7. Transactions

A transaction snapshots every open table in this store. Use it to undo a group of in-memory
changes if your callback throws.

```java
zero.dataStore().transaction(tx -> {
    orders.save(order);
    wallets.save(wallet);
});
```

- The callback commits when it returns normally.
- A callback exception rolls back the in-memory changes. Re-fetch rows after rollback because
  the store restores fresh instances from its snapshots.
- `transactionReturning` returns a value.
- A table first opened inside the callback joins the transaction.
- Transactions cannot be nested; starting a second one throws.
- `commit()` finishes the transaction, marks all opened tables dirty and waits for `flush()`.
  If this wait fails, the transaction has already ended. Check the files before retrying.

The manual form exists for code that cannot use a callback:

```java
try (DataStore.Transaction tx = zero.dataStore().transaction()) {
    orders.save(order);
    tx.commit();
}
```

Closing an unfinished manual transaction rolls it back. The store writes separate JSON files.
A crash or disk error can leave some tables persisted and others pending. Keep backups if you
need to reconcile multiple tables, and never retry a debit based only on a flush timeout.

## 8. Persistence, flush and close

- A write applies to memory and marks the table dirty.
- A single writer forces each temporary file to disk and requests an atomic move. If the
  filesystem lacks atomic moves, the writer falls back to ordinary replacement.
- `flush()` waits for the writer to drain, up to the configured timeout (five seconds by default).
- `zero.close()` rewrites all open tables synchronously and releases the store lock. The
  `dataFlushTimeout` limit does not bound shutdown.
- A failed write can surface as `ZERO-3103` on flush. A timeout is `ZERO-3104`. Check storage
  and permissions. A second flush alone does not guarantee a retry of failed writes.
- A corrupt file is renamed `<table>.json.corrupt-<timestamp>`, the table starts empty and reports
  `ZERO-3102`. The corrupt file is evidence, not deleted.
- A data directory can be opened by one live store. A second one reports `ZERO-3106`.

Do not call `dataStore().close()` yourself; `Zero` owns it.

## 9. Capacity and schema changes

Follow the [capacity guidance](../advanced/compatibility.md) and measure the actual workload.
Test first open, queries, transaction commits and shutdown with representative data. Avoid
`findAll()` in per-player loops.

There is no automatic schema migration in v1:

- A new column reads as its field default for old rows.
- A removed column keeps the unknown JSON value; it is preserved on rewrite.
- A renamed column appears absent until you migrate the data.
- A changed type must be migrated by hand or rejected by the converter.

If you need shared database access, choose a separate persistence backend. Zero ships a JSON
backend and has no built-in JDBC migration tool.

## 10. Record an order and debit a wallet

Use `Order` from section 2. This example gives a new wallet 100 coins, debits it and records
the order. Inventory delivery and pricing are application concerns.

```java
import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

@Table("wallets")
public final class Wallet extends Entity<String> {
    @Column("balance")
    private long balance;

    public Wallet() {}

    public long balance() {
        return balance;
    }

    public void balance(long value) {
        this.balance = value;
    }
}
```

```java
import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.runtime.Component;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

@Component
public final class ShopService {
    private final Repository<Order, String> orders;
    private final Repository<Wallet, String> wallets;
    private final DataStore store;

    public ShopService(Zero zero) {
        this.orders = zero.data(Order.class);
        this.wallets = zero.data(Wallet.class);
        this.store = zero.dataStore();
    }

    public void buy(Player player, Material item, int amount) {
        if (!item.isItem() || amount < 1 || amount > 64) {
            throw new IllegalArgumentException("Choose 1 to 64 items");
        }
        String playerId = player.getUniqueId().toString();
        long price = priceOf(item) * amount;
        long balance = wallets.find(playerId).map(Wallet::balance).orElse(100L);
        if (balance < price) {
            throw new IllegalStateException("Not enough coins");
        }

        Wallet updated = new Wallet();
        updated.id(playerId);
        updated.balance(balance - price);
        Order order = new Order(playerId, item.name(), amount, UUID.randomUUID().toString());
        store.transaction(tx -> {
            wallets.save(updated);
            orders.save(order);
        });
    }

    private static long priceOf(Material item) {
        return switch (item) {
            case DIAMOND -> 50;
            case EMERALD -> 30;
            default -> 10;
        };
    }
}
```

The replacement wallet leaves the stored object untouched until the callback. If
`orders.save(order)` throws inside it, the store restores the original balance in memory.

## 11. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| `ZERO-3105` invalid entity | Missing `@Table`, no public no-arg constructor, unsupported column, or an `id` column | Fix the declaration |
| `ZERO-3101` invalid table | Table name with uppercase, spaces or `-` | Use `[a-z0-9_]+` |
| `ZERO-3102` corrupt file | The JSON was edited or truncated | Inspect the quarantined file; restore from a backup |
| `ZERO-3106` store in use | Two plugin instances or a second store on the same directory | One store per directory |
| `IllegalArgumentException` on save | A unique column collides | Choose a unique value or catch and retry |
| Data lost on shutdown | The store was bypassed or `close()` never ran | Let `Zero` own the lifecycle |
| Slow query | No equality filter, an expensive sort or a large table | Narrow candidates and measure again |
| `findAll()` in a loop | Copying the whole table per player | Use `find`/`query` with a key |

## 12. How to verify it

Use a temporary test directory with disposable data for every check below.

1. Save an entity without an id and check the generated file after a flush.
2. Restart: the entity is loaded and `find` returns it.
3. Save the same id twice: the row is replaced, not duplicated.
4. Trigger a unique conflict: the row is not written.
5. Open a second store on the same directory: `ZERO-3106`.
6. Truncate the JSON file: the table starts empty, the file is quarantined, `ZERO-3102` is logged.
7. Run a transaction that throws after the first write: the first write is rolled back.
8. Delete the data directory: the table is created empty on the next start.

Test repositories through the public store, not the internal JSON classes. Keep one corruption test
and one transaction test; the rest of your tests can use an in-memory fake of the repository
interface.

## 13. Next

- [Menus and dialogs](./menus-and-dialogs.md) — render query results.
- [Signals](./signals.md) — keep a UI in sync with a table.
- [Data API reference](../../api-reference/data.mdx) — every method and operator.
