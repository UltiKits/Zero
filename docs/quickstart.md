# Quick start

Zero is a plain library, not a plugin. You add one coordinate for your server family, construct it in
`onEnable`, and close it in `onDisable`. There is no `depend`, no `connect()` and no global singleton.

## 1. Add the library

Choose one artifact:

| Artifact | Server | Platform entry |
| --- | --- | --- |
| `UltiKits-Zero` | Paper and Folia (auto-detected) | `UniversalPlatform.create(this)` |
| `UltiKits-Zero-Paper` | Paper | `new PaperPlatform(this)` |
| `UltiKits-Zero-Folia` | Folia | `new FoliaPlatform(this)` |

Shade the chosen artifact into your plugin:

```xml
<dependency>
  <groupId>com.ultikits</groupId>
  <artifactId>UltiKits-Zero</artifactId>
  <version>0.5.0</version>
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
  - com.ultikits:UltiKits-Zero:0.5.0
```

Choose exactly one access mode: shade **or** `libraries`, never both. The first `libraries` start
needs network access; later starts use Paper's cache.

## 2. Create the plugin

```java
public final class MyPlugin extends ZeroPlugin {
    @Override
    protected Platform platform() {
        return UniversalPlatform.create(this);   // or new PaperPlatform(this) / new FoliaPlatform(this)
    }

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.myplugin")     // required: your own package
                .messages("messages")            // optional: catalog directory
                .data("data")                    // optional: JSON directory
                .localeFallback(Locale.US);      // optional
    }
}
```

`platform()` is called once on the server thread; the returned `Platform` creates every adapter the
composition root needs. `scan` only reads your plugin's JAR. `enable()` runs
`DISCOVER → VALIDATE → ACTIVATE`; declaration errors are aggregated into one `ZeroException` and roll activation back. `onDisable` closes the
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
- `messages.sendTitle(player, messages.key("shop.title"), messages.key("shop.subtitle"))` shows a
  title and subtitle in the recipient's language; the default fade times are 0.5 s in, 3 s stay and
  1 s out. `messages.has(key)` reports whether a catalog path exists before you pick a fallback.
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
  not lock the sender out. A declaration takes either a literal number of seconds or a provider key:

```java
@Subcommand("buy <item>")
@Cooldown(key = "cooldowns.buy")
public void buy(Player player, @Arg("item") Material item) { ... }
```

```java
builder.cooldown("cooldowns.buy", () -> config.buyCooldown());
```

  The provider is read on every invocation, so a reload takes effect immediately; a value of zero or
  less disables the cooldown.
- `@UsageLimit` refuses a second invocation while one is in flight instead of queueing it:
  `Scope.SENDER` per sender and `Scope.ALL` across senders (console included). The refusal sends
  `command.busy`, returns immediately and never blocks the server thread:

```java
@Subcommand("rebuild")
@UsageLimit(UsageLimit.Scope.ALL)
public void rebuild(CommandSender sender) { ... }
```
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
`Duration` (`30s`, `5m`, `2h`, `3d` or ISO-8601), `Material`, `NamespacedKey`, `World` and
`List<T>`/`Set<T>` of those scalar types.
Missing keys are appended with their comments; existing comments and unknown keys survive. All
field errors are reported together with `file:path` locations, and no field or file is changed when
any of them fails. `config.reload()` re-reads the file and keeps the previous snapshot when
validation fails.

To bind an application type, register a `ConfigConverter`; it applies to a scalar field and to the
elements of `List<T>`/`Set<T>`:

```java
builder.converter(Money.class, new ConfigConverter<Money>() {
    @Override
    public Money read(Object raw) {
        return Money.parse(String.valueOf(raw));
    }

    @Override
    public Object write(Money value) {
        return value.toString();
    }
});
```

`config.save()` writes the current field values back. It validates every entry first, then replaces
existing values in place (comments and unknown keys survive) and appends missing keys; a failed
validation writes nothing.

`zero.reload()` reloads the catalog and every bound configuration in one call, returning a
`ReloadReport` with the counts and every failure:

```java
ReloadReport report = zero.reload();
if (!report.successful()) {
    report.failures().forEach(failure -> sender.sendMessage(failure.format()));
}
```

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

Page<Order> page = orders.page(
        Query.where("player_id", playerId)
                .and("amount", Query.Op.GREATER_OR_EQUAL, 2)
                .orderBy("amount", false),
        0,
        10);
```

- `Query` combines equality (`where/and` or `Op.EQUAL`) with `NOT_EQUAL`, `GREATER`,
  `GREATER_OR_EQUAL`, `LESS`, `LESS_OR_EQUAL`, `IN` and `LIKE`. Equality uses the in-memory index;
  the other operators scan the table. `LIKE` is case-insensitive and uses `%` for any sequence and
  `_` for one character.
- `Query.limit(n)` and `Query.offset(n)` narrow the result after filtering and ordering. `page`
  pages inside that window, `count` ignores it and `deleteAll(query)` respects it.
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
  `unbreakable`. `addLore(...)` appends without replacing the existing lines.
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

- `Button.of(...)` clicks are cancelled and the menu is closed before the action runs.
- `Button.refresh(...)` keeps the menu open while its action runs, which is what an action that calls
  `UiService.update` needs. `Menu.Builder.fill(icon)` fills every unused slot with an inert
  refreshing button.
- `Menu.Builder.onClose(action)` runs once when the player closes the menu, quits, or the plugin
  closes it explicitly. It is not called for the in-place refresh, and not during plugin shutdown.
- `UiService.update(player, menu)` re-renders the open menu in place (same row count); a different
  size or no open menu reopens it, and the title cannot change in place. `isOpen(player)` and
  `current(player)` inspect the session.
- `PagedMenu` handles the common list case without hand-written page math:

```java
PagedMenu<Kit> kits = PagedMenu.builder(Text.parsed("<dark_gray>Kits"), 6, kitList)
        .icon(kit -> Items.builder(kit.icon()).name(Text.plain(kit.name())).build())
        .onSelect((player, kit) -> give(player, kit))
        .build();
kits.open(zero.ui(), player, 0);
```

  The first `rows - 1` rows hold entries and the last row holds previous/next navigation. Pages are
  clamped, navigation updates in place, and an empty list still yields one empty page.
- Dialogs: `zero.ui().notice(...)`, `zero.ui().confirm(...)`, `zero.ui().form(...)`.
  `Form.Builder.onCancel(action)` runs when the cancel button is pressed; a blank required field
  re-prompts instead of cancelling.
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

@Component
public final class Restock {
    @Scheduled(periodKey = "shop.restock")
    void tick() {
        // the period comes from configuration
    }
}
```

A `periodKey`/`delayKey` resolves through `builder.scheduleTicks(key, zero -> ...)`; the callback
receives the running instance, so it can read a bound model:
`builder.scheduleTicks("shop.restock", zero -> zero.config(ShopConfig.class).restockTicks())`.
`Zero.reload()` restarts key-bound tasks with the new timing.

Every task and listener is owned by the `Zero` instance and released on `close()`. After close, new
work fails with `ZERO-5002`. An `@Async` command must schedule server-state work through
`zero.scheduler().sync(...)`, which returns the scheduled `TaskHandle`.

A component field marked `@PlayerCache` loses the quitting player's entries automatically:

```java
@Component
public final class ShopSessions {
    @PlayerCache private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
}
```

Supported shapes are `Map<UUID, ?>`, `Set<UUID>` and `Map<?, UUID>`; the field must be initialized
and must not be replaced after activation. The cache is memory-only.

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
