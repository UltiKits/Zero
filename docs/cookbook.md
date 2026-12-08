# Cookbook

Small, deliberate recipes for the "domain service" gap left by the core. They use the public Zero
contracts and no additional runtime dependency.

## Economy (Vault or an internal balance map)

Zero does not ship an economy service. Keep the balance in your own `Repository` and call Vault
through an optional adapter in your plugin:

```java
@Table("wallet")
public final class Wallet extends Entity<String> {
    @Column("balance") private long balance;
    public Wallet() {}
    public Wallet(String id) { id(id); }
}

long balance(Repository<Wallet, String> wallets, String playerId) {
    return wallets.find(playerId).map(w -> w.balance).orElse(0L);
}
```

## Teleport with a confirmation

```java
Confirm.builder(Text.plain("Teleport?"), Text.plain("You will leave the arena."))
        .onConfirm(player -> player.teleport(target))
        .build();
zero.ui().confirm(player, confirm);
```

## Mail / offline delivery

Persist an entity per recipient; deliver on join through a `Listener`:

```java
@Table("mail")
public final class Mail extends Entity<String> {
    @Column("recipient") private String recipient;
    @Column("body") private String body;
    public Mail() {}
}
```

On `PlayerJoinEvent`, query by `recipient` and mark delivered. A scheduled cleanup can delete old
rows with `@Scheduled`.

## Command with a typed arg and suggestions

```java
@Subcommand("give <player> <item> [amount]")
public void give(
        @Sender Player sender,
        @Arg(value = "player", suggest = "players") Player target,
        @Arg(value = "item", suggest = "materials") Material item,
        @Arg(value = "amount", defaultValue = "1") int amount) { ... }
```

## Player-only, console-only or both

The sender parameter type is the target policy; `@Sender` is optional:

```java
@Subcommand("open")
public void open(Player player) { ... }              // players only

@Subcommand("status")
public void status(CommandSender sender) { ... }    // console and players

@Subcommand("repair")
public void repair(ConsoleCommandSender console) { ... } // console only
```

Use `@Arg` when a `Player`-typed parameter is a target rather than the sender.

## Menu with a dynamic title

```java
Menu menu = Menu.builder(messages.key("shop.title"), 3)
        .button(13, Button.of(item, player -> player.sendMessage("Bought")))
        .build();
zero.ui().open(player, menu);
```

Remember: chest menus are `Menu`; confirmations, notices and forms are dialogs.

## Paginated menu without flicker

`PagedMenu` reserves the last row for navigation and uses `Button.refresh` with `UiService.update`,
so a page change re-renders the open inventory instead of closing and reopening it:

```java
PagedMenu<ShopItem> shop = PagedMenu.builder(messages.key("shop.title"), 6, items)
        .icon(item -> Items.builder(item.material()).name(item.name()).build())
        .onSelect((player, item) -> buy(player, item))
        .build();

zero.ui().open(player, shop.view(0, zero.ui()));
```

Pages are clamped, an empty list is one empty page and a one-page menu has no navigation. Override
the two navigation slots with `previous(slot, icon)` and `next(slot, icon)` when the defaults do not
fit. The older hand-written form still works, but remember that `Button.of` closes the menu first;
use `Button.refresh` when the action calls `update`.

## Clean up when a menu closes

`onClose` runs once when the session ends, including a player quit or `UiService.close`. It does not
run for an in-place `update`, and it does not run while the plugin is shutting down:

```java
Menu menu = Menu.builder(messages.key("shop.title"), 6)
        .button(49, Button.of(closeIcon, viewer -> zero.ui().close(viewer)))
        .onClose(viewer -> sessions.remove(viewer.getUniqueId()))
        .build();
zero.ui().open(player, menu);
```

## Right-click buys a stack

```java
Button.of(icon, (player, click) -> {
    int amount = click == ClickKind.RIGHT ? 64 : 1;
    shops.buy(player, item, amount);
});
```

`ClickKind` also distinguishes `SHIFT_LEFT`, `SHIFT_RIGHT`, `MIDDLE`, `DOUBLE_CLICK` and `OTHER`.

## Persist an item stack

Store the encoded stack in a normal string column; Paper migrates the NBT payload across versions:

```java
@Table("kits")
public final class Kit extends Entity<String> {
    @Column("owner") private String owner;
    @Column("icon")  private String icon;   // Items.encode(stack)
    public Kit() {}
}

kits.save(new Kit(owner, Items.encode(icon)));
ItemStack restored = Items.decode(kit.icon);
```

`Items.encodeAll(ItemStack[])` / `Items.decodeAll(String)` do the same for an inventory-sized array;
`Items.isEncoded(text)` validates untrusted input.

## Atomic multi-table write

```java
zero.dataStore().transaction(tx -> {
    wallets.save(wallet.withdraw(price));
    orders.save(new Order(playerId, item, amount));
});
```

The callback commits when it returns and rolls back when it throws. It spans every table in the
store; there is no cross-store transaction. A table opened for the first time with `zero.data(...)`
inside the callback joins the same transaction:

```java
zero.dataStore().transaction(tx -> {
    orders.save(new Order(playerId, item, amount));
    Repository<Audit, Long> audit = zero.data(Audit.class); // first access, same transaction
    audit.save(new Audit(playerId, "order"));
});
```

## Find rows by range or set

```java
List<Order> expensive = orders.query(
        Query.where("amount", Query.Op.GREATER_OR_EQUAL, 10)
                .and("item", Query.Op.IN, List.of("DIAMOND", "EMERALD"))
                .orderBy("amount", false));

int removed = orders.deleteAll(Query.where("amount", Query.Op.LESS, 1));
```

Equality uses the in-memory index; range and `IN` scan the table. A stored `null` never matches a
range operator. `findFirst(query)` returns one ordered result, and `exists(query)` answers without
materializing a list.

## Typed configuration collections

`@Entry` binds `List<T>` and `Set<T>` of the supported scalar types, not just strings:

```java
@Entry(path = "shop.featured")
private List<Material> featured = List.of(Material.DIAMOND);

@Entry(path = "shop.blocked-worlds")
private Set<String> blockedWorlds = Set.of("creative");
```

The generated missing-key block stays a normal YAML list; reload and validation behave like scalar
fields.

## Deferred localized text

`Text.of(key, args...)` keeps the key and its arguments together, which is what item names and lore
stored before a viewer is known need:

```java
ItemSpec icon = Items.builder(Material.EMERALD)
        .name(Text.of(messages.key("shop.price"), Arg.number("price", price)))
        .build();
icon.name().ifPresent(name -> player.sendMessage(messages.render(player, name)));
```

`Items.render(spec, messages, viewer)` renders such a name or lore in the viewer's locale.

## Config-bound cooldown

A provider reads the current configuration on every invocation, so `/reload` changes the cooldown
without a restart:

```java
@Subcommand("buy <item>")
@Cooldown(key = "cooldowns.buy")
public void buy(Player player, @Arg("item") Material item) { ... }
```

```java
builder.cooldown("cooldowns.buy", () -> config.buyCooldown());
```

A resolved value of zero or less disables the cooldown. A provider that throws is reported as a
command failure and refuses the invocation.

## Runtime settings that survive a restart

`ConfigModel.save()` writes the current field values after validating them; comments and unknown
keys survive:

```java
config.economyEnabled(false);
config.save();          // throws ZeroException when a constraint fails; nothing is written
```

To reload the catalog and every configuration model in one call:

```java
ReloadReport report = zero.reload();
report.failures().forEach(failure -> getLogger().warning(failure.format()));
```

## Session cache with automatic cleanup

`@PlayerCache` removes the quitting player's entries from the supported collection shapes:

```java
@Component
public final class Sessions {
    @PlayerCache private final Map<UUID, Session> open = new ConcurrentHashMap<>();
}
```

The field must be initialized, must not be static or `@Autowired`, and must not be replaced after
activation. The cache is memory-only; persist durable data through a `Repository`.

## Per-player language

```java
builder.localeResolver(audience -> {
    if (audience instanceof Player player) {
        return languages.getOrDefault(player.getUniqueId(), Locale.US);
    }
    return Locale.US;
});
```

`Messages`, item names and every dialog label rendered through `messages` then use that locale. The
default resolver reads the client locale and falls back to `localeFallback`.

## Form with typed inputs

```java
Form.builder(Text.plain("Configure"))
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
        })
        .build();
```

Answers stay strings: a toggle is `"true"`/`"false"`, a number has no trailing `.0`, and a choice is
the selected option id.

## Title and subtitle without a client mod

`Messages.sendTitle` renders the two parts per recipient in that recipient's language. The default
fade times are 0.5 s in, 3 s stay and 1 s out; pass explicit `Duration`s when the moment needs its
own pacing:

```java
messages.sendTitle(player, messages.key("shop.title"), messages.key("shop.subtitle"));

messages.sendTitle(
        player,
        Text.parsed("<gold>Sold!"),
        Text.plain("+<price> coins", Arg.number("price", price)),
        Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500));
```

The subtitle is required; pass `Text.plain("")` for a title-only moment. `Messages.has(key)` lets a
plugin choose between its own catalog entry and a literal fallback without rendering first.

## React after a configuration reload

`ConfigModel.onReload()` runs after every successful reload — a direct `reload()` or a
`Zero.reload()` — and never during activation. Its job is to invalidate state derived from the old
values:

```java
@ConfigFile("config.yml")
public final class ShopConfig extends ConfigModel {
    @Entry(path = "shop.title") private String title = "Shop";

    private String renderedTitle;

    public String renderedTitle() {
        if (renderedTitle == null) {
            renderedTitle = title;
        }
        return renderedTitle;
    }

    @Override
    protected void onReload() {
        renderedTitle = null;
    }
}
```

Start-up work still belongs in `@PostConstruct`; the hook only sees reloads.

## Tune a schedule from configuration

`@Scheduled(periodKey = ...)` resolves its timing through a provider. The provider receives the
running `Zero`, so it can read the bound configuration without a static holder:

```java
builder.scheduleTicks("shop.restock", zero -> zero.config(ShopConfig.class).restockTicks());

@Component
public final class Restock {
    @Scheduled(periodKey = "shop.restock")
    void tick() { ... }
}
```

Exactly one of `period` and `periodKey` is allowed; `delayKey` is optional and a negative delay is
treated as zero. An unknown key or a resolved period of zero or less fails activation with
`ZERO-4103`. `Zero.reload()` re-reads the provider and restarts the task with a fresh phase, so an
operator change applies without a restart; a provider that throws keeps the previous schedule and
appears in the `ReloadReport`.

## Reset a cooldown from a command

`@Cooldown(key = ...)` reads its value from a supplier on every invocation, so the supplier is also
the reset point:

```java
private final Map<UUID, Long> lastUse = new ConcurrentHashMap<>();

builder.cooldown("shop.buy", () -> {
    long last = lastUse.getOrDefault(playerId, 0L);
    return (int) Math.max(0, 30 - (System.currentTimeMillis() - last) / 1000);
});

// /shop cd-reset <player>
lastUse.remove(target.getUniqueId());
```

For a plain in-memory cooldown that Zero owns, keep the map in your service and clear the entry; no
library call is needed.

## Menu by row and column, with a border

```java
Menu menu = Menu.builder(Text.parsed("<dark_gray>Homes"), 3)
        .fillBorder(Items.builder(Material.GRAY_STAINED_GLASS_PANE).name(Text.plain(" ")).build())
        .button(1, 1, Items.builder(Material.RED_BED).name(Text.plain("base")).build(),
                player -> teleportHome(player, "base"))
        .build();
zero.ui().open(player, menu);
```

`button(row, column, ...)` accepts `0..rows-1` and `0..8`; an explicit button always wins over the
border and over `fill(...)`. Both fill helpers use inert refreshing buttons, so a click never closes
the menu by accident.

## Bind a Location through ConfigConverter

Zero's built-in configuration types are scalars, `Material`, `NamespacedKey` and `World`. A `Location`
is a plugin-defined value: register a converter instead of adding four fields.

```java
builder.converter(Location.class, new ConfigConverter<>() {
    @Override
    public Location read(String value) {
        String[] parts = value.split(",");
        World world = Bukkit.getWorld(parts[0]);
        if (world == null) {
            throw new IllegalArgumentException("unknown world: " + parts[0]);
        }
        return new Location(world,
                Double.parseDouble(parts[1]), Double.parseDouble(parts[2]),
                Double.parseDouble(parts[3]));
    }

    @Override
    public String write(Location value) {
        return value.getWorld().getName() + "," + value.getX() + "," + value.getY() + ","
                + value.getZ();
    }
});
```

A converter applies to a scalar field and to `List<T>`/`Set<T>` elements; `read` returning `null` or
throwing is a validation failure reported with the `file:path` location.

## Apply a data component the allowlist does not cover

`ItemSpec.Builder.data(...)` applies any component. It is a raw escape hatch: the component reaches
the rendered stack but is **not** written to the JSON snapshot, so `Items.read(stack)` cannot restore
it and the renderer has to set it again on every render.

```java
ItemSpec blade = Items.builder(Material.DIAMOND_SWORD)
        .name(Text.parsed("<gold>Blade of Zero"))
        .data(DataComponentTypes.RARITY, ItemRarity.EPIC)
        .build();
```

Prefer the controlled `component(...)`/`flag(...)` methods when the component is on the allowlist —
those survive a snapshot round-trip.
