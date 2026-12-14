---
title: "Components and injection"
description: "The component scan, constructor injection, lifecycle callbacks and what the container owns."
---

A declared `@Component` or `@Service` has one instance per running `Zero`. Inject dependencies in a
constructor so a test can create the service directly. An entity repository comes from the data
store, which needs the entity class to choose its table.

```java
@Service
public final class ShopService {
    private final Repository<Order, String> orders;

    public ShopService(DataStore store) {
        this.orders = store.repository(Order.class);
    }

    public long orderCount() {
        return orders.count();
    }
}
```

Here `Order` is a plugin-defined `@Table` class extending `Entity<String>`. The first repository
access loads the table on the global thread. For a service that rarely needs the table, keep the
store and request the repository at first use.

## What gets discovered

`ZeroPlugin` scans the package containing the main class named in the descriptor and its subpackages.
Use `configure` for more packages or individual classes.

```java
@Override
protected void configure(ZeroBuilder builder) {
    builder.scan("com.example.shared")
           .component(ShopService.class)
           .command(ShopCommand.class)
           .config(ShopConfig.class);
}
```

A plain `JavaPlugin` can make the same declarations on
`Zero.builder(this, PaperPlatform.create(this))` before `enable()`, or on `Zero.builder(this)` when
the plugin implements `PlatformFactory`.
Scanning reads the plugin JAR or its class directory. A dependency shaded into that JAR under a
matching prefix can be scanned too. Prefer a narrow prefix. Repeated discoveries of one class in
the same role are merged. Use concrete top-level classes, including when declaring them explicitly.
Nested classes are skipped by scanning and rejected as explicit declarations.

## How an injection point is resolved

1. **Choose a constructor.** Annotate at most one with `@Autowired`. Otherwise Zero selects the
   sole constructor or, if there are several, the no-argument constructor. A private selection is
   invalid. Constructor parameters are required.
2. **Resolve by type.** For a component, Zero searches assignable classes. Each component defaults
   to priority zero. The unique highest `@Priority` wins. A tie, multiple matching external
   services or a mixture of services and components produces `ZERO-4102`.
3. **Select by name when needed.** Annotate the component class with `@Name("primary")` and use
   the same annotation on a matching constructor parameter, method parameter or field.
   Keep names unique across the component set.
4. **Inject members.** After construction, Zero sets `@Autowired` fields, then calls annotated
   methods. Fields must be mutable instance fields. A missing unnamed dependency leaves a field
   annotated `@Autowired(required = false)` at its initial value. Method parameters are required.
5. **Run lifecycle hooks.** `@PostConstruct` runs after injection. A failure rolls back startup.
   `@PreDestroy` runs in reverse creation order at close. Both callbacks take no arguments.

A circular dependency raises `ZERO-4101`. Move the shared operation into a third service that
both constructors can depend on. For a missing bean (`ZERO-4103`), check the scan prefix,
annotation and explicit declarations before changing the constructor.

## Built-in dependencies

| Registration | Injectable types |
| --- | --- |
| Host and runtime, available at startup | `JavaPlugin`, `Logger`, `Zero`, `RuntimeBackend`, `Scheduler` |
| Services initialized on first use | `Messages`, `TextBackend`, `ItemRenderer`, `UiService`, `SelectionService`, `SignalScope`, `DataStore` |
| Bound configuration | The concrete `@ConfigFile` class declared or scanned before startup |

Injecting `Messages` alone leaves the UI and data store unopened. Ask for `DataStore` or `Zero`
to obtain a repository. Generic type arguments alone cannot identify a table at an injection point.
Keep `@ConfigFile` models separate from components. Use `onBound()` for their first bound values
and `onReload()` for subsequent updates.

## State and scheduled work

A singleton can own per-player state. Keep the collection initialized and stable for the lifetime
of the component.

```java
@Component
public final class ShopSessions {
    @PlayerCache private final Map<UUID, SignalScope> sessions = new ConcurrentHashMap<>();
    private final SignalScope root;

    public ShopSessions(SignalScope root) {
        this.root = root;
    }

    public SignalScope session(UUID playerId) {
        return sessions.computeIfAbsent(playerId, id -> root.fork("shop-" + id));
    }
}
```

Call `session` on the global thread. On player quit, `@PlayerCache` removes a UUID key, set entry
or matching map value. In a `Map<UUID, ?>` it closes removed `AutoCloseable` values. In a
`Map<?, UUID>` it closes the corresponding keys. The third supported shape is `Set<UUID>`.
Static fields, fields also annotated `@Autowired` and unsupported shapes fail with `ZERO-4104`.
Close a session yourself if you remove it manually. For Folia, account for the thread delivering
the quit event before using this pattern with thread-confined resources.

A managed component can also own a periodic callback.

```java
@Component
public final class Heartbeat {
    @Scheduled(delay = 20, period = 200)
    void tick() {
        // Runs on the global thread every 200 ticks.
    }
}
```

See [scheduling](../guides/scheduling.md) for provider-backed intervals and
[reactive state](../guides/signals.md) for child scope lifetimes.
