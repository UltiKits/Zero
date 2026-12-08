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

`UiService.update` re-renders the open menu in place. Keep the row count stable and put the page
inside the menu object:

```java
void showPage(Player player, int page, List<ItemSpec> entries) {
    Menu.Builder builder = Menu.builder(messages.key("shop.title"), 6);
    for (int slot = 0; slot < Math.min(45, entries.size() - page * 45); slot++) {
        ItemSpec icon = entries.get(page * 45 + slot);
        builder.button(slot, Button.of(icon, viewer -> buy(viewer, icon)));
    }
    builder.button(48, Button.of(previousIcon, viewer -> showPage(viewer, page - 1, entries)));
    builder.button(50, Button.of(nextIcon, viewer -> showPage(viewer, page + 1, entries)));
    zero.ui().update(player, builder.build());
}
```

`update` falls back to `open` when the player has no menu or the row count changed; the inventory
title cannot change without reopening.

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
player.sendMessage(messages.render(player, icon.name().orElseThrow()));
```

`Items.render(spec, messages, viewer)` renders such a name or lore in the viewer's locale.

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
