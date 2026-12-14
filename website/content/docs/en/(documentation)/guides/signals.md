---
title: "Reactive state"
description: "Own state in scopes, derive values, run effects and integrate the graph with menus and reloads."
---

A shop menu shows the remaining stock of an item. A writable signal holds the count, a
computed signal derives the sold-out flag and an effect updates a viewer when that count
changes. This guide connects stock, a reloadable limit and a menu session.

## 1. Track a change

Inject `SignalScope` or obtain it from `zero.signals()`. Run this code on the global thread.

```java
Signal<Integer> stock = signals.state(10);
ReadOnlySignal<Boolean> soldOut = signals.computed(ref -> stock.get() <= 0);

signals.effect(ref -> {
    if (ref.watch(soldOut)) {
        logger.info("Sold out");
    }
});
```

`stock` is the source of truth. `soldOut` is derived. The effect runs once immediately and again
when `stock` invalidates `soldOut`. A change from 10 to 9 still runs the effect, even though
`soldOut` stays false. For a one-time transition, compare the previous and current flag in the
effect. A repeated write of 9 is suppressed at the state signal.

## 2. The three node types

| Node | Created with | Mutable | Reads |
| --- | --- | --- | --- |
| State | `signals.state(value)` | Yes, through `set`/`update` | Any thread (last published value) |
| Computed | `signals.computed(ref -> ...)` | No | Global thread; lazy and memoized |
| Effect | `signals.effect(ref -> ...)` | — | Runs immediately, then after changes |

A `Signal<T>` is a writable state node; `ReadOnlySignal<T>` is the view you expose to consumers.
`Signal extends ReadOnlySignal`, so you can keep the writable reference private and hand out the
read-only one:

```java
@Component
public final class Stock {
    private final Signal<Integer> value;
    private final ReadOnlySignal<Integer> view;

    public Stock(SignalScope signals) {
        this.value = signals.state(10);
        this.view = value.asReadOnly();
    }

    public ReadOnlySignal<Integer> view() {
        return view;
    }

    public void remove(int amount) {
        if (amount <= 0) throw new IllegalArgumentException("Amount must be positive");
        value.update(current -> Math.max(0, current - amount));
    }
}
```

## 3. State and equality

```java
Signal<Integer> count = signals.state(0);
count.set(1);
count.update(current -> current + 1);
```

- A write that compares equal to the current value does **not** invalidate dependents. The default
  equality is `Objects.equals`; pass a `BiPredicate<T, T>` to `signals.state(initial, equality)` for
  a custom rule, for example comparing records by id.
- Values are non-null. Rejecting `null` early prevents a whole class of effect exceptions.
- Do not mutate an object stored in a signal. Replace it: a change inside a mutable list is invisible
  to the graph.

## 4. Computed values

`computed` is lazy and memoized:

```java
ReadOnlySignal<Integer> total = signals.computed(ref ->
        ref.watch(price) * ref.watch(quantity));

int now = total.get();   // computes once
int again = total.get(); // cached
```

- The first read computes; later reads return the cached value until a dependency changes.
- `get()` registers a dependency when called during an evaluation; `peek()` reads without tracking.
- A computation must be pure. Writing a signal from a computed value fails with `ZERO-4204`.
- Resources created by the computation can be released with `ref.onDispose(...)`; cleanups run before
  the next computation and when the node is disposed.
- A computed signal must be read on the global thread.

Use `peek()` sparingly: it is the right tool inside an effect that must not re-run for one particular
read, and the wrong tool when you actually want the dependency.

## 5. Effects and batching

```java
Subscription subscription = signals.effect(ref -> {
    int stock = ref.watch(stockSignal);
    if (stock == 0) {
        logger.info("Sold out");
    }
});
```

- The body runs immediately on the global thread, then again after any signal it read changed.
- Writes performed by the body settle before the outer call returns.
- `ref.onDispose(...)` registers cleanup for this evaluation.
- The returned `Subscription` disposes the effect; `dispose()` is idempotent.
- A first-run failure throws `ZERO-4205` and disposes the effect. A later failure is reported to the
  scope's failure handler and the effect stays subscribed.
- An effect must not create nodes, close scopes or dispose subscriptions; those operations fail with
  `ZERO-4204`.
- If effects keep invalidating each other, the update guard stops after 100 dispatch rounds and
  reports `ZERO-4206`. That is a bug in the graph, not a limit to work around.

Batch related writes so observers see one settled state:

```java
signals.batch(() -> {
    stock.set(stock.get() - amount);
    revenue.update(current -> current + amount);
});
```

Reads inside the batch see each write immediately; effects run once at the end of the outermost
batch. Nested batches settle at the outer end.

## 6. Scopes and ownership

A **scope** owns its nodes. The root is created on first injection or accessor use.
`Zero.close()` disposes it after the components’ `@PreDestroy` callbacks.

```java
SignalScope root = zero.signals();
SignalScope cart = root.fork("cart-" + playerId);
try (cart) {
    // nodes created from `cart`
}
```

Rules:

- A child may depend on its own signals and on signals from its ancestors, including its parent.
- A dependency on a child, a sibling or an unrelated graph fails with `ZERO-4201`.
- Closing a child does not close the parent; closing the parent closes children first.
- After close, using a node fails with `ZERO-4203`.
- `fork()` names are for failure messages only; they are not unique keys.

The usual pattern is one root scope plus a child per player or per arena. `@PlayerCache` closes the
child for you:

```java
@Component
public final class Carts {
    private final SignalScope root;
    @PlayerCache private final Map<UUID, SignalScope> scopes = new ConcurrentHashMap<>();

    public Carts(SignalScope root) {
        this.root = root;
    }

    public SignalScope of(Player player) {
        return scopes.computeIfAbsent(player.getUniqueId(),
                id -> root.fork("cart-" + id));
    }
}
```

`Map<UUID, SignalScope>` is exactly what `@PlayerCache` understands: it removes the entry and closes
the `AutoCloseable` value when the player quits.

## 7. Async loading

```java
AsyncSignal<List<String>> names = signals.async(
        zero.scheduler(),
        this::readNamesFromFile);

List<String> visible = names.get().valueOrElse(List.of());
// Later, when the file changes, call names.refresh() on the global thread.
```

- `signals.async(scheduler, loader)` starts the loader on an async thread immediately.
- The result is published on the global thread.
- `AsyncSignal<T>` is a `ReadOnlySignal<AsyncValue<T>>`; `get()` returns the current
  `AsyncValue.Loading`, `Data` or `Error`.
- `get().previousValue()` keeps the last successful value while a new load is in flight, so a
  view does not flash empty.
- `refresh()` supersedes the in-flight load; a late result is discarded.
- Closing the scope stops delivery.
- The loader may read an external file. Keep Bukkit objects and Zero repository calls on the
  owning server thread. Publish immutable results.

```java
ReadOnlySignal<AsyncValue<List<String>>> value = names;
signals.effect(ref -> {
    AsyncValue<List<String>> current = ref.watch(value);
    if (current.isLoading()) {
        logger.fine("Reloading names");
    } else if (current.error().isPresent()) {
        logger.warning("Name load failed: " + current.error().get().getMessage());
    }
});
```

## 8. Threading and failures

| Operation | Thread |
| --- | --- |
| Create scope, state, computed, effect, fork, batch | Global |
| `Signal.set` / `update` | Global |
| State `get` (snapshot) | Any |
| Computed `get`, effect body | Global |
| `AsyncSignal.refresh` | Global |
| Async loader | Async |
| `isClosed` | Any |

Common codes:

| Code | Meaning |
| --- | --- |
| `ZERO-4201` | Dependency on a descendant/sibling/foreign signal |
| `ZERO-4202` | Graph operation off the global thread |
| `ZERO-4203` | Use after disposal |
| `ZERO-4204` | Illegal operation during an evaluation/batch (write in computed, node creation in effect) |
| `ZERO-4205` | Effect or cleanup failed |
| `ZERO-4206` | Update did not settle after 100 rounds |
| `ZERO-4207` | A cleanup failed while closing the scope |

## 9. Integrating with a menu and a reload

On Paper, give each open menu a child scope. Read the **shared** stock signal in the
effect. Copying its current value into a new state signal would disconnect the menu from
later stock changes.

```java
import com.ultikits.zero.api.item.Items;
import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.api.ui.Menu;
import com.ultikits.zero.api.ui.UiService;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.text.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

@Component
public final class StockMenu {
    private final SignalScope root;
    private final UiService ui;

    public StockMenu(SignalScope root, UiService ui) {
        this.root = root;
        this.ui = ui;
    }

    public void open(Player player, ReadOnlySignal<Integer> stock) {
        SignalScope view = root.fork("stock-" + player.getUniqueId());
        try {
            ui.open(player, menu(stock.peek(), view));
            view.effect(ref -> {
                int remaining = ref.watch(stock);
                if (player.isOnline() && ui.isOpen(player)) {
                    ui.update(player, menu(remaining, view));
                }
            });
        } catch (RuntimeException failure) {
            view.close();
            throw failure;
        }
    }

    private Menu menu(int remaining, SignalScope view) {
        var icon = Items.builder(Material.DIAMOND)
                .name(Text.plain("In stock: " + remaining)).build();
        return Menu.builder(Text.plain("Shop"), 1)
                .button(0, 4, icon, p -> p.sendMessage("Stock: " + remaining))
                .onClose(p -> view.close())
                .build();
    }
}
```

Inject `Stock` and `StockMenu` into a command, then call `stockMenu.open(player, stock.view())`.
The first effect run happens immediately. Keep the close hook on **each** menu produced by
`update`, because the current menu owns the next close notification. A normal close, quit or
replacement with `open` releases the child. The root closes remaining children at shutdown.

For a reloadable setting, inject `SignalScope` into a config model. Initialize the signal in the
constructor, publish file values in `onBound` and republish them in `onReload`.

```java
@ConfigFile("limits.yml")
public final class ShopLimits extends ConfigModel {
    @Entry @Range(min = 1, max = 64)
    private int maxItems = 16;
    private final Signal<Integer> capacity;

    public ShopLimits(SignalScope root) {
        capacity = root.state(maxItems);
    }

    @Override protected void onBound() { capacity.set(maxItems); }
    @Override protected void onReload() { capacity.set(maxItems); }

    public ReadOnlySignal<Integer> capacity() { return capacity.asReadOnly(); }
}
```

A failed validation skips the hook. If the hook itself throws, the model already contains
the new values. Check the [reload report](./configuration.md) before reporting success.

## 10. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| Effect never re-runs | The value was mutated in place | Replace it with `set` |
| `ZERO-4202` | Wrote or evaluated a computed off the global thread | Hop with `scheduler.sync` |
| `ZERO-4204` in a computed | The computation writes a signal | Move the write to an effect or a command |
| `ZERO-4204` in an effect | Created a node or closed a scope inside the effect | Create nodes outside; use `onDispose` |
| `ZERO-4201` | A child depends on a sibling/descendant | Keep dependencies on the same scope or an ancestor |
| `ZERO-4206` | Two effects keep invalidating each other | Read with `peek()` or restructure the graph |
| Player data leaks | Child scope never closed | `@PlayerCache Map<UUID, SignalScope>` |
| UI shows stale text | The effect updates a cache but never re-renders | Update the menu or the item after the change |

## 11. How to verify it

For unit tests, create a scope with an explicit thread guard:

```java
SignalScope scope = SignalScope.create(() -> true, failure -> fail(failure));
Signal<Integer> value = scope.state(1);
ReadOnlySignal<Integer> doubled = scope.computed(ref -> ref.watch(value) * 2);
AtomicInteger seen = new AtomicInteger();

Subscription effect = scope.effect(ref -> seen.set(ref.watch(doubled)));
value.set(2);

assertEquals(4, seen.get());
effect.dispose();
scope.close();
```

Checklist for a server test:

1. Change a source signal and confirm the effect runs once.
2. Batch two writes; confirm one effect run.
3. Close a child scope and confirm its nodes throw `ZERO-4203`.
4. Quit a player with a cached scope and confirm `isClosed()`.
5. Reload a config that feeds a signal and confirm the view changes.
6. Run a write from an async thread and confirm `ZERO-4202`.

## 12. When not to use signals

- You need persistence, not notification. Use the data slice.
- You need a one-off calculation. Call a method.
- You need to poll an external system. A task is simpler.
- You need cross-plugin state. There is no global graph by design.

Signals are for state that several parts of your plugin read and that changes during a session. If
only one method reads a value, a plain field is easier to reason about.

## 13. Next

- [Scheduling](./scheduling.md) — timers that feed signals.
- [Menus and dialogs](./menus-and-dialogs.md) — re-rendering a view.
- [Signals API reference](../../api-reference/signals.mdx) — every method and factory.
