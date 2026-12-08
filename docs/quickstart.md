# Quick start

Zero is a plain library, not a plugin. You add one coordinate, construct it in `onEnable`, and close
it in `onDisable`. There is no `depend`, no `connect()` and no global singleton.

## 1. Add the library

Shade it into your plugin:

```xml
<dependency>
  <groupId>com.ultikits</groupId>
  <artifactId>UltiKits-Zero</artifactId>
  <version>0.3.0</version>
  <scope>compile</scope>
</dependency>
```

Relocate `com.ultikits.zero` if you shade; never relocate Adventure, Gson, SnakeYAML or Paper types.

Or let Paper resolve it before `onEnable`:

```yaml
name: MyPlugin
main: com.example.myplugin.MyPlugin
version: '1.0.0'
api-version: '1.21'
libraries:
  - com.ultikits:UltiKits-Zero:0.3.0
```

Choose exactly one mode: shade **or** `libraries`, never both. The first `libraries` start needs
network access; later starts use Paper's cache.

## 2. Create the plugin

```java
public final class MyPlugin extends ZeroPlugin {
    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.myplugin")     // required: your own package
                .messages("messages")            // optional: catalog directory
                .data("data")                    // optional: JSON directory
                .localeFallback(Locale.US);      // optional
    }
}
```

`scan` only reads your plugin's JAR. `enable()` runs `DISCOVER → VALIDATE → ACTIVATE`; declaration
errors are aggregated into one `ZeroException` and roll activation back. `onDisable` closes the
instance: listeners, tasks and the data store are released in reverse order.

Anything available from `Zero`:

| Accessor | Returns |
| --- | --- |
| `zero.config(MyConfig.class)` | the bound `@ConfigFile` model |
| `zero.data(Order.class)` | the `Repository<Order, String>` |
| `zero.dataStore()` | the store for `transaction(...)` and `flush()` |
| `zero.messages()` | the message facade |
| `zero.items()` | the item renderer |
| `zero.ui()` | menus and dialogs |
| `zero.scheduler()` | tick-based scheduling |
| `zero.plugin()` / `zero.logger()` | the host plugin and its logger |

Components receive the same objects by constructor injection.

## 3. Messages and locales

Catalogs live in `plugins/MyPlugin/messages/<locale>.yml` as flat nested YAML:

```yaml
shop:
  bought: "<green>Bought <white><item></white> for <gold><price></gold>."
  cooldown: "<red>Wait <seconds>s before using this again."
```

```java
messages.send(player, messages.key("shop.bought"),
        Arg.string("item", item.name()),
        Arg.number("price", price));
```

- `Text.plain` never parses MiniMessage; `Text.parsed` is for trusted templates; `Text.key` resolves
  in the catalog at render time. `Text.of(key, args...)` and `Text.parsed(template, args...)` carry
  arguments with the value, which is what item names, lore and stored labels need:
  `Text.of(messages.key("shop.price"), Arg.number("price", price))`.
- `send` renders once per recipient, so `messages.send(server, key)` localizes per player.
- `forEachRecipient`, `sendActionBar` and `sendOrDefault` cover broadcasts, action bars and fallback
  text. `render(text, locale, args...)` renders in an explicit locale when no audience is available.
- A missing key renders as `namespace:path` and logs one warning per key and locale; it never throws.
- To store a language per player, install a `LocaleResolver`:

```java
builder.localeResolver(audience ->
        audience instanceof Player player ? languages.getOrDefault(player.getUniqueId(), Locale.US)
                : Locale.US);
```

## 4. Commands

```java
@Command(name = "shop", aliases = {"s"}, permission = "shop.use", description = "Buy and sell")
public final class ShopCommand {
    private final ShopService shops;

    public ShopCommand(ShopService shops) {
        this.shops = shops;
    }

    @Subcommand("buy <item> [amount]")
    @Cooldown(3)
    public void buy(Player player,
                    @Arg(value = "item", suggest = "materials") Material item,
                    @Arg(value = "amount", defaultValue = "1") int amount) {
        shops.buy(player, item, amount);
    }

    @Subcommand(value = "reload", requireOp = true)
    public void reload(CommandSender sender) {
        shops.reload();
    }

    @Subcommand("sell <item>")
    @Async
    public void sell(@Sender Player player, @Arg("item") Material item) {
        shops.sell(player, item);
    }

    @Subcommand("give <target> <item>")
    public void give(CommandSender sender,
                     @Arg("target") Player target,
                     @Arg(value = "item", suggest = "materials") Material item) {
        target.getInventory().addItem(new ItemStack(item));
    }
}
```

- Built-in argument types: `String`, `int`/`long`/`double`/`float`, `boolean`, enums, `UUID`,
  `Player`, `OfflinePlayer`, `World`, `Material`, `NamespacedKey`, `Duration`, `Ticks`, `Text` and
  `String[]` (greedy, last).
- Built-in suggestion keys: `players`, `worlds`, `materials`, `booleans`; add your own with
  `builder.suggestion("homes", (sender, prefix) -> ...)`.
- Register custom argument types with `builder.argument(MyType.class, parser)`.
- An unannotated `CommandSender` subtype is inferred as the sender: `Player` makes the route
  player-only, `ConsoleCommandSender` makes it console-only, and `CommandSender` accepts both.
  `@Sender` remains available for explicitness; `@Arg` always wins, so `@Arg Player target` is a
  target argument rather than the sender.
- `@Cooldown` is per sender and route, and is stamped only after the arguments bind, so a typo does
  not lock the sender out.
- No-argument invocation and `/shop help` print the generated help. If you declare a `help` route,
  it takes precedence over the generated help.
- A failing command method is logged with `ZERO-1106` and the sender receives `command.error`.
- Commands are registered through the command map; you do not edit `plugin.yml`.

## 5. Configuration

```java
@ConfigFile("config.yml")
public final class ShopConfig extends ConfigModel {
    @Entry(path = "shop.enabled", comment = "Enable the shop.")
    private boolean enabled = true;

    @Entry(path = "shop.max-items")
    @Range(min = 1, max = 64)
    private int maxItems = 16;

    @Entry(path = "shop.owner")
    private UUID owner = UUID.randomUUID();

    @Entry(path = "shop.timeout")
    private Duration timeout = Duration.ofSeconds(30);
}
```

Supported field types: `String`, `boolean`, numeric primitives and wrappers, enums, `UUID`,
`Duration` (`30s`, `5m`, `2h`, `3d` or ISO-8601) and `List<T>`/`Set<T>` of those scalar types.
Missing keys are appended with their comments; existing comments and unknown keys survive. All
field errors are reported together with `file:path` locations, and no field or file is changed when
any of them fails. `config.reload()` re-reads the file and keeps the previous snapshot when
validation fails.

## 6. Data

```java
@Table("orders")
public final class Order extends Entity<String> {
    @Column("player_id") private String playerId;
    @Column("item")      private String item;
    @Column("amount")    private int amount;

    public Order() {}
}

Repository<Order, String> orders = zero.data(Order.class);
orders.save(new Order());

List<Order> page = orders.query(
                Query.where("player_id", playerId)
                        .and("amount", Query.Op.GREATER_OR_EQUAL, 2)
                        .orderBy("amount", false))
        .subList(0, 10);
```

- `Query` combines equality (`where/and` or `Op.EQUAL`) with `NOT_EQUAL`, `GREATER`,
  `GREATER_OR_EQUAL`, `LESS`, `LESS_OR_EQUAL` and `IN`. Equality uses the in-memory index; the other
  operators scan the table.
- `find`, `findFirst`, `exists`, `saveAll`, `deleteAll(Query)` and `deleteAll()` are available on
  every repository; `findFirst` honors query ordering.
- Multi-table atomic writes go through the store:

```java
zero.dataStore().transaction(tx -> {
    orders.save(order);
    wallets.save(wallet);
});
```

The callback commits when it returns and rolls back when it throws. A table opened for the first
time through `zero.data(...)` inside the callback joins the same transaction. `flush()` waits for
the writer; `close()` flushes synchronously.

## 7. Items

```java
ItemSpec spec = Items.builder(Material.DIAMOND_SWORD)
        .name(Text.parsed("<gold>Blade of Zero"))
        .lore(Text.plain("Right-click to open the shop."))
        .marker("shop:blade")
        .build();

ItemStack stack = zero.items().render(spec);
```

- `ItemSpec` is immutable; the controlled data-component allowlist is `max_stack_size`,
  `max_damage`, `damage`, `enchantment_glint_override`, `item_model`, `tooltip_style` and
  `unbreakable`.
- `Items.read(stack)` rebuilds the spec from the JSON snapshot; `ItemMarker.forPlugin(plugin)` scopes
  the marker keys to your plugin. `spec.toBuilder()` derives a modified spec without rebuilding
  every field.
- Persist an arbitrary stack with:

```java
String encoded = Items.encode(stack);     // Base64 of Paper's NBT bytes
ItemStack decoded = Items.decode(encoded);
```

The payload is versioned NBT that Paper migrates; it is not a cross-server protocol.

## 8. UI

Chest menus:

```java
Menu menu = Menu.builder(Text.parsed("<dark_gray>Shop"), 3)
        .button(13, Button.of(Items.builder(Material.EMERALD)
                        .name(Text.parsed("<green>Buy")).build(),
                player -> shops.buy(player, Material.DIAMOND, 1)))
        .button(14, Button.of(Items.builder(Material.HOPPER).build(),
                (player, click) -> shops.stack(player, click == ClickKind.RIGHT ? 64 : 1)))
        .build();

zero.ui().open(player, menu);
```

- Clicks are cancelled and the menu is closed before the action runs.
- `Menu.Builder.onClose(action)` runs once when the player closes the menu, quits, or the plugin
  closes it explicitly. It is not called for the in-place refresh, and not during plugin shutdown.
- `UiService.update(player, menu)` re-renders the open menu in place (same row count); a different
  size or no open menu reopens it, and the title cannot change in place.
- Dialogs: `zero.ui().notice(...)`, `zero.ui().confirm(...)`, `zero.ui().form(...)`.
- Forms support text, toggle, number-range and single-choice inputs; answers arrive as strings:

```java
Form.builder(Text.plain("Configure"))
        .text("name", Text.plain("Name"), true)
        .toggle("enabled", Text.plain("Enabled"), true)
        .number("amount", Text.plain("Amount"), 1, 64, 1, 8)
        .onSubmit(answers -> { /* "true", "8", ... */ })
        .build();
```

## 9. Scheduling and listeners

```java
zero.scheduler().runLater(Ticks.ofSeconds(1), () -> player.sendMessage(Text.plain("1s")));
zero.scheduler().runRepeating(Ticks.of(20), Ticks.of(20), task -> {
    if (done()) {
        task.cancel();
    }
});

@Component
public final class JoinListener implements Listener {
    @PostConstruct
    void init() {
        // dependencies are injected before this runs
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().sendMessage(Text.plain("Welcome"));
    }
}

@Component
public final class Heartbeat {
    @Scheduled(delay = 20, period = 200)
    void tick() {
        // every 10 seconds
    }
}
```

Every task and listener is owned by the `Zero` instance and released on `close()`. After close, new
work fails with `ZERO-5002`. An `@Async` command must schedule server-state work through
`zero.scheduler().sync(...)`.

## 10. When something is wrong

- Activation errors are aggregated: read the `ZERO-*` codes, fix the declarations, restart.
- Runtime errors carry a code and are logged with context; command failures also send a short receipt
  to the sender.
- `docs/error-codes/README.md` is the code catalog; `COMPATIBILITY.md` lists the reserved framework
  message keys.
- `/reload` makes old commands inert; restart after changing the command tree.

## 11. Next steps

- [Cookbook](cookbook.md) — pagination, item persistence, transactions and per-player language.
- [Migration from UltiTools](migration/ultitools.md) — the compiling mapping table.
- [COMPATIBILITY.md](../COMPATIBILITY.md) — what is promised; [PROJECT.md](../PROJECT.md) — the
  contribution gates.
