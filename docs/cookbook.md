# Cookbook

These Paper examples combine Zero services for common plugin tasks. Start with the
[quick start](quickstart.md) if you need a build file, or see the
[demo plugin](../examples/zero-demo/README.md) for complete source and resources.

| Goal | Recipes |
| --- | --- |
| Add commands without scanning the whole plugin | [Plugin entry and commands](#plugin-entry-and-commands) |
| Reload settings or change an interval | [Configuration and timing](#configuration-and-timing) |
| Open a menu, confirm a teleport or collect input | [Menus and dialogs](#menus-and-dialogs) |
| Localize a title or save an item | [Messages and items](#messages-and-items) |
| Store balances, mail and orders | [Repositories and transactions](#repositories-and-transactions) |
| Track sessions, load data or return to a player context | [Player state and background work](#player-state-and-background-work) |

Each recipe is a fragment. Put public top-level classes in separate files, command methods in
an `@Command` class and builder calls before `enable()`. Examples assume you have the indicated
services, player, domain objects and callbacks. The command annotation `@Arg` and the message
value `Arg` live in different packages. Use a qualified name when both occur in one file.
Run server and repository operations on the global thread. Review
[Folia's region requirements](../website/content/docs/en/%28documentation%29/advanced/folia-and-regions.md) for a Folia deployment.

## Plugin entry and commands

### Adopt Zero on an existing JavaPlugin

Keep your existing superclass. Declare only the command and configuration you want Zero to manage.
Pass the platform explicitly with `PaperPlatform.create(this)`; a plugin that implements
`PlatformFactory` can keep the one-argument builder. This example assumes the plugin bundles
`messages/en.yml`.

```java
public final class MyPlugin extends JavaPlugin {
    private Zero zero;

    @Override
    public void onEnable() {
        if (!new File(getDataFolder(), "messages/en.yml").isFile()) {
            saveResource("messages/en.yml", false);
        }
        zero = Zero.builder(this, PaperPlatform.create(this))
                .config(ShopConfig.class)
                .command(ShopCommand.class)
                .enable();
    }

    @Override
    public void onDisable() {
        if (zero != null) {
            zero.close();
            zero = null;
        }
    }
}
```

Installing the command initializes messages. The UI and data store remain unopened until
something requests them. Add `.component(ShopService.class)` for one service or
`.scan("com.example.shop")` to discover a package. See
[progressive adoption](../website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md) for the managed lifecycle.

### Command with a typed arg and suggestions

```java
@Subcommand(value = "give <player> <item> [amount]", permission = "shop.give")
public void give(
        Player sender,
        @Arg(value = "player", suggest = "players") Player target,
        @Arg(value = "item", suggest = "materials") Material item,
        @Arg(value = "amount", defaultValue = "1") int amount) {
    if (!item.isItem() || item.isAir() || amount < 1 || amount > item.getMaxStackSize()) {
        sender.sendMessage("Choose a valid item and stack size.");
        return;
    }
    var leftovers = target.getInventory().addItem(new ItemStack(item, amount));
    sender.sendMessage(leftovers.isEmpty() ? "Delivered" : "Some items did not fit");
}
```

Suggestions help with typing. Keep the permission and value checks in the actual command.
Handle partial inventory insertion explicitly before charging a player.

### Player-only, console-only or both

```java
@Subcommand("open")
public void open(Player player) { player.sendMessage("Welcome!"); }

@Subcommand("status")
public void status(CommandSender sender) { sender.sendMessage("Ready"); }

@Subcommand("maintenance")
public void maintenance(ConsoleCommandSender console) { console.sendMessage("Console only"); }
```

Zero infers the sender from its type. `@Sender` is optional. Use `@Arg("player")` on a target
player to distinguish it from the sender.

### Select nearby players or entities

```java
@Subcommand("near")
public void near(Player sender) {
    zero.selection()
            .playersNear(sender.getLocation(), 10)
            .filter(other -> !other.equals(sender))
            .forEach(other -> other.sendMessage("You are near " + sender.getName()));
}
```

Use `entitiesNear(...)` for all nearby entities, including players. A snapshot fixes the list of
references. Copy immutable values such as UUIDs before handing the result to a worker.

### Reset a cooldown from a command

The built-in `@Cooldown` provider supplies a duration. It has no per-player reset operation.
When an operator must clear one player's timer, keep that timer in your command class and
omit `@Cooldown` on the route.

```java
private final Map<UUID, Long> lastUse = new HashMap<>();

@Subcommand("claim")
public void claim(Player player) {
    long now = System.nanoTime();
    UUID id = player.getUniqueId();
    Long previous = lastUse.get(id);
    if (previous != null && now - previous < Duration.ofSeconds(30).toNanos()) {
        player.sendMessage("Please wait before claiming again.");
        return;
    }
    lastUse.put(id, now);
    player.sendMessage("Claim accepted");
}

@Subcommand(value = "reset <player>", permission = "shop.cooldown.reset")
public void reset(CommandSender sender, @Arg("player") Player target) {
    lastUse.remove(target.getUniqueId());
    sender.sendMessage("Cooldown cleared");
}
```

This example uses synchronous routes only. Entries survive a reconnect within the same runtime.
For a long-lived server, periodically remove expired entries or move the map into a service with
an explicit retention policy.

## Configuration and timing

### React after a configuration reload

Use `onBound()` to initialize derived values after the first file read. `onReload()` sees the
new values after every successful reload. This model also supplies the next few recipes.

```java
@ConfigFile("config.yml")
public final class ShopConfig extends ConfigModel {
    @Entry(path = "shop.title") private String title = "Shop";
    @Entry(path = "shop.enabled") private boolean enabled = true;
    @Entry(path = "shop.cooldown") private int cooldown = 5;
    @Entry(path = "shop.period") @Range(min = 1) private int period = 200;
    private Text caption;

    @Override
    protected void onBound() { refreshCaption(); }

    @Override
    protected void onReload() { refreshCaption(); }

    private void refreshCaption() { caption = Text.plain(title.strip()); }

    public Text caption() { return caption; }
    public boolean enabled() { return enabled; }
    public void enabled(boolean value) { enabled = value; }
    public int buyCooldown() { return cooldown; }
    public int restockTicks() { return period; }
}
```

If validation fails, the previous values remain. A throwing reload hook runs after the model
has changed. Avoid making the hook depend on the reload order of unrelated configuration files.

### Config-bound cooldown

In `ZeroPlugin.configure`, register a supplier. The lambda reads the model later, when a command
checks its cooldown. The `zero()` accessor is unavailable during `configure` itself.

```java
builder.cooldown("cooldowns.buy", () -> zero().config(ShopConfig.class).buyCooldown());
```

```java
@Subcommand("buy <item>")
@Cooldown(key = "cooldowns.buy")
public void buy(Player player, @Arg("item") Material item) {
    player.sendMessage("Selected " + item.name());
}
```

The next cooldown check uses the reloaded value in seconds. A nonpositive result disables the
check for that invocation. An exception from the supplier refuses the command.

### Tune a schedule from configuration

The provider receives the activating `Zero` instance, so it can read a bound configuration
before the plugin's enable hook runs.

```java
builder.scheduleTicks("shop.restock", zero -> zero.config(ShopConfig.class).restockTicks());
```

```java
@Component
public final class Restock {
    private int stock;

    @Scheduled(delay = 20, periodKey = "shop.restock")
    void tick() { stock = Math.min(stock + 1, 64); }
}
```

Register the configuration and component explicitly or through scanning. A positive period is
required. A negative literal delay is invalid. A negative value returned by a delay provider
becomes zero. `Zero.reload()` restarts key-bound tasks with fresh timing. A failing provider
retains the previous schedule and adds a diagnostic to the reload report.

### Typed configuration collections

Add these fields to a configuration model. The YAML writer emits missing collections as lists.

```java
@Entry(path = "shop.featured")
private List<Material> featured = List.of(Material.DIAMOND);

@Entry(path = "shop.blocked-worlds")
private Set<String> blockedWorlds = Set.of("creative");
```

### Runtime settings that survive a restart

```java
ShopConfig config = zero.config(ShopConfig.class);
config.enabled(false);
config.save();
```

A validation failure prevents the file write. Changes you made to fields in Java still exist
in memory. To reread all bound models, reload the catalog and refresh key-bound schedules, use
the runtime report and check catalog warnings in the server log.

```java
ReloadReport report = zero.reload();
report.failures().forEach(failure -> zero.logger().warning(failure.format()));
```

### Bind a Location through ConfigConverter

This converter uses a four-element YAML sequence such as `[world, 12, 64, -8]`. It preserves the
world name and coordinates. Add yaw and pitch if the destination also needs orientation.

```java
builder.converter(Location.class, new ConfigConverter<>() {
    @Override
    public Location read(Object raw) {
        if (!(raw instanceof List<?> parts) || parts.size() != 4
                || parts.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Expected [world, x, y, z]");
        }
        World world = Bukkit.getWorld(parts.get(0).toString());
        if (world == null) {
            throw new IllegalArgumentException("Unknown world " + parts.get(0));
        }
        Location result = new Location(world,
                Double.parseDouble(parts.get(1).toString()),
                Double.parseDouble(parts.get(2).toString()),
                Double.parseDouble(parts.get(3).toString()));
        result.checkFinite();
        return result;
    }

    @Override
    public Object write(Location value) {
        value.checkFinite();
        return List.of(value.getWorld().getName(), value.getX(), value.getY(), value.getZ());
    }
});
```

A registered converter applies to a scalar or collection elements of the same type. Throw
`IllegalArgumentException` for invalid input so the binder can report the file and path.
See [configuration](../website/content/docs/en/%28documentation%29/guides/configuration.md) for supported built-in types.

## Menus and dialogs

### Menu with a dynamic title

```java
Text title = Text.of(messages.key("shop.title"), Arg.string("name", player.getName()));
Menu menu = Menu.builder(title, 3)
        .button(13, Button.of(item, viewer -> viewer.sendMessage("Selected")))
        .build();
zero.ui().open(player, menu);
```

Define `shop.title` in your catalog, for example as `"<gold>Shop for <name>"`. Here `Arg` is
`com.ultikits.zero.kernel.text.Arg`. The menu builder takes a `Text`. Use `Text.key(...)`
for a catalog key without arguments.

### Paginated menu without flicker

```java
List<Material> items = Arrays.stream(Material.values())
        .filter(material -> material.isItem() && !material.isAir())
        .toList();
PagedMenu<Material> shop = PagedMenu.builder(Text.key(messages.key("shop.title")), 6, items)
        .icon(material -> Items.builder(material).name(Text.plain(material.name())).build())
        .onSelect((viewer, material) -> viewer.sendMessage(material.name()))
        .build();
shop.open(zero.ui(), player, 0);
```

`PagedMenu` reserves the last row for refreshing navigation buttons. Use
`previous(slot, icon)` and `next(slot, icon)` to choose distinct slots in that row.
Pages are clamped, an empty list has one empty page and a single page has no navigation.
See [ShopCommand.java](../examples/zero-demo/src/main/java/com/example/zerodemo/ShopCommand.java)
for a runnable example.

### Clean up when a menu closes

```java
Menu menu = Menu.builder(Text.plain("Shop"), 6)
        .button(49, Button.of(closeIcon, viewer -> viewer.sendMessage("Closed")))
        .onClose(viewer -> sessions.remove(viewer.getUniqueId()))
        .build();
zero.ui().open(player, menu);
```

A close callback runs once on a real close, including a quit or `UiService.close`. It can run
before a `Button.of` action. A menu update or plugin shutdown skips the callback. Provide separate
shutdown cleanup if the session holds resources.

### Right-click buys a stack

```java
Button buy = Button.of(icon, (viewer, click) -> {
    if (click == ClickKind.LEFT || click == ClickKind.RIGHT) {
        int amount = click == ClickKind.RIGHT ? icon.material().getMaxStackSize() : 1;
        shops.buy(viewer, icon.material(), amount);
    }
});
```

Here `shops.buy` is your purchase service. Recheck price, balance and inventory capacity there.
The handler ignores shift, middle, double and other clicks. Use `Button.refresh` for actions that
need the inventory to remain open.

### Menu by row and column, with a border

```java
Menu menu = Menu.builder(Text.parsed("<dark_gray>Homes"), 3)
        .fillBorder(Items.builder(Material.GRAY_STAINED_GLASS_PANE).name(Text.plain(" ")).build())
        .button(1, 1, Items.builder(Material.RED_BED).name(Text.plain("base")).build(),
                viewer -> teleportHome(viewer, "base"))
        .build();
zero.ui().open(player, menu);
```

Rows and columns are zero-based. Valid columns are `0..8`. An explicit button wins over a fill.
`fillBorder` wins over `fill` on the outer ring. Both use inert refreshing buttons.

### Teleport with a confirmation

```java
Location destination = target.clone();
Confirm confirm = Confirm.builder(Text.plain("Teleport?"), Text.plain("You will leave the arena."))
        .onConfirm(viewer -> viewer.teleportAsync(destination))
        .build();
zero.ui().confirm(player, confirm);
```

Keep the destination independent of later changes to the original `Location`. Check permissions
and destination validity again in the callback if they can change while the dialog is open.

### Form with typed inputs

```java
Form form = Form.builder(Text.plain("Configure"))
        .text("name", Text.plain("Name"), true)
        .toggle("enabled", Text.plain("Enabled"), true)
        .number("amount", Text.plain("Amount"), 1, 64, 1, 8)
        .choice("mode", Text.plain("Mode"), List.of(
                new Form.Option("buy", Text.plain("Buy")),
                new Form.Option("sell", Text.plain("Sell"))), "buy")
        .onSubmit(answers -> {
            boolean enabled = Boolean.parseBoolean(answers.get("enabled"));
            int amount = Integer.parseInt(answers.get("amount"));
            String mode = answers.get("mode");
            player.sendMessage(answers.get("name") + " " + mode + " " + amount + " " + enabled);
        })
        .build();
zero.ui().form(player, form);
```

The answer map contains strings. Toggles produce `"true"` or `"false"`, whole numbers omit
the trailing `.0` and choices return the option ID. Required blank text reopens the form.

## Messages and items

### Per-player language

```java
Map<UUID, Locale> languages = new ConcurrentHashMap<>();
builder.localeResolver(audience -> {
    if (audience instanceof Player player) {
        return languages.getOrDefault(player.getUniqueId(), Locale.US);
    }
    return Locale.US;
});
```

Populate the map with player preferences from your plugin. The default resolver uses the client
locale and `localeFallback`. A custom resolver replaces it. Keep lookups fast and avoid I/O
during rendering.

### Deferred localized text

```java
ItemSpec icon = Items.builder(Material.EMERALD)
        .name(Text.of(messages.key("shop.price"), Arg.number("price", price)))
        .build();
ItemStack stack = zero.items().render(icon, player);
```

The default renderer resolves the text for the viewer and uses the plugin's marker. To read
that snapshot later, call `Items.read(stack, ItemMarker.forPlugin(zero.plugin()))`.

### Title and subtitle without a client mod

```java
messages.sendTitle(player, messages.key("shop.title"), messages.key("shop.subtitle"));

messages.sendTitle(
        player,
        Text.parsed("<gold>Sold!"),
        Text.parsed("+<price> coins", Arg.number("price", price)),
        Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500));
```

The default fade is 0.5 s in, 3 s stay and 1 s out. Pass `Text.plain("")` for a blank subtitle.
Use `Text.parsed` for a template containing placeholders and `Text.plain` for literal text.

### Persist an item stack

```java
@Table("kits")
public final class Kit extends Entity<String> {
    @Column("icon") private String icon;

    public Kit() {}

    public Kit(String owner, ItemStack stack) {
        id(owner);
        icon = Items.encode(stack);
    }

    public ItemStack icon() { return Items.decode(icon); }
}
```

Use the owner's UUID string as the ID for one kit per player.

```java
Repository<Kit, String> kits = zero.data(Kit.class);
String owner = player.getUniqueId().toString();
kits.save(new Kit(owner, stack));
ItemStack restored = kits.find(owner).orElseThrow().icon();
```

Use `Items.encodeAll` and `Items.decodeAll` to preserve inventory order and empty slots.
`Items.isEncoded` attempts to decode a single stack. It cannot establish payload ownership.

### Apply a data component the allowlist does not cover

```java
ItemSpec prize = Items.builder(Material.EMERALD)
        .name(Text.parsed("<gold>Grand prize"))
        .data(DataComponentTypes.RARITY, ItemRarity.EPIC)
        .build();
```

Raw `data(...)` values reach the rendered stack but are omitted from the JSON snapshot read by
`Items.read`. Use `component(...)` or `flag(...)` for supported values that should survive a
snapshot round trip.

## Repositories and transactions

### Economy with an internal wallet

Use your own table for balances or integrate an external service such as Vault in your plugin.
Store integer minor units to avoid rounding errors.

```java
@Table("wallet")
public final class Wallet extends Entity<String> {
    @Column("balance") private long balance;

    public Wallet() {}

    public Wallet(String playerId, long balance) {
        id(playerId);
        this.balance = balance;
    }

    public long balance() { return balance; }
}
```

```java
Repository<Wallet, String> wallets = zero.data(Wallet.class);
long balance = wallets.find(playerId).map(Wallet::balance).orElse(0L);
```

When changing a balance, save a replacement object with the same ID. Repository reads expose
live entities. Mutating a returned object in place can leave a stale index.

### Mail and offline delivery

```java
@Table("mail")
public final class Mail extends Entity<String> {
    @Column("recipient") private String recipient;
    @Column("body") private String body;

    public Mail() {}

    public Mail(String recipient, String body) {
        this.recipient = recipient;
        this.body = body;
    }

    public String body() { return body; }
}
```

A managed `Listener` can deliver queued messages on join. Inject `Zero` into the listener.

```java
@EventHandler
public void onJoin(PlayerJoinEvent event) {
    Player player = event.getPlayer();
    Repository<Mail, String> mail = zero.data(Mail.class);
    for (Mail row : mail.query(Query.where("recipient", player.getUniqueId().toString()))) {
        player.sendMessage(row.body());
        mail.delete(row.id());
    }
}
```

A crash between delivery and persistence can cause duplicate messages. For valuable rewards,
record a stable claim ID and check it before granting the reward.

### Multi-table write with rollback

The wallet and mail tables belong to the same store. Record a debit and a receipt together on the
global thread. Here `playerId` is a UUID string and `price` is a positive amount in minor units.

```java
Repository<Wallet, String> wallets = zero.data(Wallet.class);
zero.dataStore().transaction(tx -> {
    Wallet wallet = wallets.find(playerId).orElseThrow();
    if (price <= 0 || wallet.balance() < price) {
        throw new IllegalArgumentException("Invalid amount or insufficient balance");
    }
    wallets.save(new Wallet(playerId, wallet.balance() - price));
    Repository<Mail, String> mail = zero.data(Mail.class);
    mail.save(new Mail(playerId, "Payment received: " + price));
});
```

A table first opened inside the callback joins the transaction. Throwing from the callback
restores the in-memory snapshots. Commit waits for a flush. A disk failure during commit can
leave the files inconsistent, and a transaction cannot reverse an external payment or a message
already sent. See [persistence and recovery](../COMPATIBILITY.md#6-persistence-and-capacity-json-backend-v1).

### Find rows by range or set

Use the `Order` entity from the [data guide](../website/content/docs/en/%28documentation%29/guides/data.md).

```java
Repository<Order, String> orders = zero.data(Order.class);
List<Order> largeOrders = orders.query(
        Query.where("amount", Query.Op.GREATER_OR_EQUAL, 10)
                .and("item", Query.Op.IN, List.of("DIAMOND", "EMERALD"))
                .orderByDesc("amount"));
```

A query without equality scans the table. A stored `null` never matches a range operator.
`findFirst(query)` honors the result window. `exists(query)` checks all matching rows,
regardless of the window.

## Player state and background work

### Session cache with automatic cleanup

```java
@Component
public final class Sessions {
    @PlayerCache private final Set<UUID> active = new HashSet<>();

    public void start(Player player) { active.add(player.getUniqueId()); }
    public boolean active(Player player) { return active.contains(player.getUniqueId()); }
}
```

Keep the field initialized, mutable, non-static and free of `@Autowired`. Use the same collection
for the component lifetime. Quit removes the UUID. In a `Map<UUID, ?>`, the removed value is
closed if it implements `AutoCloseable`. In a `Map<?, UUID>`, that applies to the removed key.
A close failure logs `ZERO-4105` and cleanup continues.

### Wait for the player's next click

```java
public void select(Player player) {
    ZeroListener listener = zero.listener(PlayerInteractEvent.class)
            .ignoreCancelled(true)
            .filter(event -> event.getPlayer().equals(player)
                    && event.getAction() == Action.RIGHT_CLICK_BLOCK
                    && event.getClickedBlock() != null)
            .expiresAfter(Ticks.ofSeconds(30))
            .eventHandler(event -> {
                player.sendMessage(Component.text(
                        "Selected " + event.getClickedBlock().getType()));
                return true;
            })
            .build();
    listener.register();
}
```

The filter selects one player and one action, the handler returns `true` to remove the listener
after the click, and the deadline removes it when the player never clicks. Register from the
global thread; a command method or a synchronous event handler already runs there. `unregister()`
is idempotent, and the same handle can be registered again. Keep long-lived listeners as
components that implement `Listener`; this builder is for the next matching event.

### Per-player state with a child scope

```java
@Component
public final class PlayerSessions {
    private final SignalScope signals;
    @PlayerCache private final Map<UUID, Session> sessions = new HashMap<>();

    public PlayerSessions(SignalScope signals) {
        this.signals = signals;
    }

    public Signal<Integer> score(Player player) {
        return sessions.computeIfAbsent(
                player.getUniqueId(), id -> new Session(signals.fork("player-" + id))).score();
    }

    private record Session(SignalScope scope, Signal<Integer> score) implements AutoCloseable {
        Session(SignalScope scope) {
            this(scope, scope.state(0));
        }

        @Override
        public void close() { scope.close(); }
    }
}
```

On Paper, quit closes the session and disposes its nodes. If you remove an entry yourself,
close the removed session too. On Folia, check the event thread before relying on automatic
disposal of a global-only resource.

### Derive a cart total from a shared price

```java
Signal<Integer> price = root.state(5);
try (SignalScope cart = root.fork("cart")) {
    Signal<Integer> quantity = cart.state(2);
    ReadOnlySignal<Integer> total =
            cart.computed(ref -> ref.watch(quantity) * ref.watch(price));
    price.set(6);
    int amount = total.get(); // 12
}
```

A child can watch its own signals and those of its ancestors. Closing the child disposes the
quantity and total while the price remains available in the root. For a persistent cart, retain
the child for the session and close it when the cart expires.

### Derive server state from configuration

Use a model hook to update a signal on both first bind and reload. An effect can then apply the
value without requiring every reload command to duplicate the update.

```java
@ConfigFile("market.yml")
public final class MarketConfig extends ConfigModel {
    @Entry private boolean enabled = true;
    private final Signal<Boolean> open;

    public MarketConfig(SignalScope signals) {
        open = signals.state(false);
    }

    @Override
    protected void onBound() { open.set(enabled); }

    @Override
    protected void onReload() { open.set(enabled); }

    public ReadOnlySignal<Boolean> open() { return open.asReadOnly(); }
}
```

```java
@Component
public final class MarketStatus {
    public MarketStatus(SignalScope signals, MarketConfig config, Logger logger) {
        signals.effect(ref -> logger.info(ref.watch(config.open()) ? "Open" : "Closed"));
    }
}
```

Declare both classes or scan their package. The effect runs immediately and reruns after a
change. Equal writes leave it idle.

### Load data without blocking the server

Use `AsyncSignal` for independent file I/O. This example reads a plugin-owned text file, one
announcement per line. Capture the path on the global thread. Keep Zero repository operations
and live server access out of the worker.

```java
@Component
public final class Announcements {
    private final AsyncSignal<List<String>> lines;

    public Announcements(SignalScope signals, Scheduler scheduler, JavaPlugin plugin) {
        Path file = plugin.getDataFolder().toPath().resolve("announcements.txt");
        lines = signals.async(scheduler, () -> {
            try {
                return List.copyOf(Files.readAllLines(file));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
    }

    public void refresh() { lines.refresh(); }

    public void send(Player player) {
        AsyncValue<List<String>> state = lines.get();
        if (state.error().isPresent()) {
            player.sendMessage("Could not load announcements");
        } else if (state.previousValue().isPresent()) {
            state.previousValue().orElseThrow().forEach(player::sendMessage);
        } else {
            player.sendMessage("Loading...");
        }
    }
}
```

Call `refresh()` on the global thread after replacing the file. A refresh retains the last
successful value during loading. Superseded loads cannot publish, and closing the scope stops
delivery. See [reactive state](../website/content/docs/en/%28documentation%29/guides/signals.md) for error handling and disposal.

### Load once, then return to the player's context

`ExecutionService` is the explicit alternative to a signal when the value is needed once and the
work must return to the player. The supplier runs on a worker; `thenOn(player, ...)` delivers on the
player's own context (the main thread on Paper, the owning region on Folia). The supplier must not
touch live server state. Repository and configuration access stays on the global thread.

```java
@Component
public final class ProfileLoader {
    private final ExecutionService executors;
    private final PlayerDatabase database;
    private final Logger logger;

    public ProfileLoader(ExecutionService executors, PlayerDatabase database, Logger logger) {
        this.executors = executors;
        this.database = database;
        this.logger = logger;
    }

    public void load(Player player) {
        UUID id = player.getUniqueId();
        executors.async(() -> database.load(id))
                .thenOn(player, profile -> player.sendMessage("Level: " + profile.level()))
                .onError(failure -> logger.log(Level.WARNING, "Could not load " + id, failure));
    }

    public void heal(Player player) {
        executors.entity(player).execute(() -> player.setHealth(20));
    }
}
```

`executors.entity(player)` follows the player across teleports and skips the action if the player
has left before it runs. `onError` runs on the producing context, so an error handler that touches
the player must hop explicitly with `thenOn(player, ...)` or `executors.entity(player).execute(...)`.
A `PlayerHandle#execute` also works but resolves the target on the global thread; in a Folia region
handler, prefer the live `Player` and `executors.entity(player)`. See
[execution contexts](../website/content/docs/en/api-reference/execution.mdx) and
[Folia and regions](../website/content/docs/en/%28documentation%29/advanced/folia-and-regions.md).
