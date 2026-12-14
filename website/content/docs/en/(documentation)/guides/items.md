---
title: "Items"
description: "Build specs, add components, localise names and persist items without mutating a shared stack."
---

An `ItemStack` is mutable server state. An `ItemSpec` is an immutable description: material, amount,
name, lore, a few controlled data components and an optional marker. You build a spec once, reuse it
for every player, render it to a stack when the server needs one, and read it back from a stack when
you need the description again.

This guide builds shop icons, adds components, persists an item across restarts and avoids the two
mistakes that cost the most time: mutating a shared `ItemStack` and rendering a catalog key without a
`Messages` instance.

## 1. Build an item

```java
ItemSpec icon = Items.builder(Material.DIAMOND)
        .name(Text.parsed("<aqua>Diamond"))
        .lore(Text.plain("Right-click to buy."), Text.plain("Price: 50 coins"))
        .amount(1)
        .build();
```

`ItemSpec` is immutable. Builder calls mutate and return the builder. Call `build()` to freeze a spec.
Use `icon.toBuilder().amount(2).build()` to derive another without changing the first.

| Builder | Meaning |
| --- | --- |
| `builder(Material)` | Starts a spec |
| `amount(int)` | Stack size, 1–64 |
| `name(Text)` | Display name |
| `lore(Collection<Text>)` / `lore(Text...)` | Replaces lore |
| `addLore(Text...)` | Appends lore |
| `glow()` | Enchanted glint without an enchantment |
| `customModelData(Integer)` | Legacy custom model data |
| `marker(String)` | Plugin marker written to the stack |
| `component(type, value)` | A controlled valued component |
| `flag(type)` | The controlled `unbreakable` flag |
| `data(type, value)` / `data(type)` | Any component outside the allowlist |
| `build()` | Freezes the spec |

## 2. Render it

```java
ItemStack stack = zero.items().render(icon);
```

In the built-in renderer, `render(icon)` uses shared `zero:` metadata keys and no catalog.
Pass a viewer to resolve key-backed text in the viewer's locale and store the snapshot under
your plugin's keys.

```java
ItemStack localized = zero.items().render(icon, player);
```

The static helpers exist for code without a `Zero`:

```java
ItemStack stack = Items.render(spec);                    // default marker, no catalog keys
ItemStack localized = Items.render(spec, messages, player);
ItemStack scoped = Items.render(spec, marker);           // a plugin-scoped marker
```

`Items.render(spec)` does not resolve `Text.key`/`Text.of` values. If a name or lore line uses a
catalog key, render with `Messages` (or with `zero.items()` and a viewer).

## 3. Text, lore and localisation

```java
ItemSpec kit = Items.builder(Material.CHEST)
        .name(Text.of(messages.key("kit.name"), Arg.string("name", "Starter")))
        .addLore(Text.parsed("<gray>Contains:"))
        .addLore(Text.plain("- 1 diamond sword"))
        .addLore(Text.of(messages.key("kit.expires"), Arg.number("days", 7)))
        .build();
```

- `Text.plain` is never parsed; use it for user input and literal text.
- `Text.parsed` is trusted MiniMessage.
- `Text.of(key, args...)` resolves at render time in the viewer's locale; the arguments travel with
  the text, which matters for names and lore displayed to different players.
- `lore(...)` replaces the list; `addLore(...)` appends. Mixing them in a chain is easy to get wrong:
  call `lore` once and then only `addLore`.

## 4. Data components

The controlled table is deliberately small:

| Allowlisted valued component | Key |
| --- | --- |
| Max stack size | `minecraft:max_stack_size` |
| Max damage | `minecraft:max_damage` |
| Damage | `minecraft:damage` |
| Glint override | `minecraft:enchantment_glint_override` |
| Item model | `minecraft:item_model` |
| Tooltip style | `minecraft:tooltip_style` |

The only allowlisted flag is `minecraft:unbreakable`. The example uses
`io.papermc.paper.datacomponent.DataComponentTypes`.

```java
ItemSpec sword = Items.builder(Material.DIAMOND_SWORD)
        .name(Text.parsed("<gold>Blade"))
        .flag(DataComponentTypes.UNBREAKABLE)
        .component(DataComponentTypes.MAX_DAMAGE, 500)
        .build();
```

`component`/`flag` reject a type outside the allowlist. For anything else — enchantments, attributes,
custom model data, potion contents — use `data(...)`:

```java
ItemSpec enchanted = Items.builder(Material.DIAMOND_SWORD)
        .data(DataComponentTypes.ENCHANTMENTS, enchantments)
        .build();
```

Raw components are applied to the rendered stack **after** the controlled ones and are **not**
written to the JSON snapshot. `Items.read(stack)` returns a spec without them, so a renderer has to
re-apply them on every render. That is the trade: the allowlist is snapshot-safe and portable, raw
components are powerful but not persisted.

`ItemSpec.allowedComponent(key)` returns the type for a key or `null`; the keys use the
`minecraft:` prefix.

## 5. Markers and reading an item back

A marker is a short string written into persistent data. It is how you recognise an item that your
plugin owns:

```java
ItemSpec shopIcon = Items.builder(Material.EMERALD)
        .name(Text.parsed("<green>Buy diamond"))
        .marker("shop:buy-diamond")
        .build();

ItemMarker marker = ItemMarker.forPlugin(zero.plugin());
ItemStack stack = zero.items().render(shopIcon, player);
Optional<ItemSpec> read = Items.read(stack, marker);
Optional<String> action = marker.readFrom(stack);
```

Use the matching key pair for the renderer that produced the stack.

| Built-in render call | Read the spec with | Read the optional marker string with |
| --- | --- | --- |
| `zero.items().render(spec, player)` | `Items.read(stack, marker)` | `marker.readFrom(stack)` |
| `Items.render(spec, marker)` | `Items.read(stack, marker)` | `marker.readFrom(stack)` |
| `zero.items().render(spec)` or `Items.render(spec)` | `Items.read(stack)` | `ItemMarker.read(stack)` |
| `Items.render(spec, messages, player)` | `Items.read(stack)` | `ItemMarker.read(stack)` |

The two keys have different jobs. For UltiShop, `ultishop:item_spec` holds the JSON snapshot
and `ultishop:item_marker` holds the optional label. A label must match
`[A-Za-z0-9_.:-]{1,64}`. Omitting it still gives you a readable snapshot.
`Items.read` returns an empty optional when the selected snapshot key is missing or invalid.
A valid snapshot represents the original spec, even if the mutable stack later changes.

## 6. Persisting an arbitrary stack

For an item a player obtained, not a spec you built, use the codec:

```java
String encoded = Items.encode(stack);       // Base64 of Paper's versioned NBT bytes
ItemStack restored = Items.decode(encoded);
```

- `encodeAll`/`decodeAll` handle `ItemStack[]`.
- `isEncoded` tries to decode a single stack. Avoid decoding twice when you already need the result.
- The payload is versioned by Minecraft, not by Zero. It migrates across server versions but is not a
  cross-server protocol and should not be parsed by another tool.
- Store the string in a column (`@Column("item") private String item;`) and decode on read.
- Do not use `encode` for catalog-built icons; a spec plus a marker is smaller, readable and
  localisable.

## 7. Items in menus

Menus render a `Button` from an `ItemSpec`; the platform renders it for the viewing player when the
menu opens:

```java
Button buy = Button.of(
        Items.builder(Material.DIAMOND)
                .name(Text.of(messages.key("shop.buy-name"), Arg.number("price", 50)))
                .build(),
        player -> shops.buy(player, Material.DIAMOND, 1));
```

A menu icon should be a spec, not a stack: the same spec is reused for every player and re-rendered
per viewer. If you need per-player lore, build the spec inside the click handler or a menu factory,
not once at module load.

## 8. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| Name shows `ultishop:shop.name` | A key-backed `Text` rendered without `Messages` | Use `zero.items().render(spec, viewer)` or `Items.render(spec, messages, viewer)` |
| Item has no lore after a later `lore(...)` | `lore` replaces the list | Use `addLore` after the initial `lore` |
| `Items.read` always empty | The snapshot is absent, invalid or stored under a different key | Render and read with the same `ItemMarker` |
| Raw enchantment disappears after a re-render | Raw components are not snapshotted | Use a renderer that re-applies them, or a controlled component |
| `IllegalArgumentException` on `component` | The type is outside the allowlist | Use `data(...)` for raw components |
| Item is duplicated or shared | You kept one mutable `ItemStack` and handed it to multiple players | Keep the `ItemSpec`, render per use |
| `encode` output changes across versions | NBT is versioned by the server | Treat it as opaque persisted data |

## 9. How to verify it

1. Render the same spec for two players with different locales; names and lore must differ.
2. Place the item in a chest, restart, and read it back with the same marker.
3. Read an unrelated item and expect `Optional.empty()`. A rendered spec without a label should still round-trip.
4. Add a raw enchantment and re-render from the snapshot: it is gone; document that for your own
   code.
5. Run a user name containing `<red>` through `Text.plain`/`Arg.string`; it must not colour the item.
6. Encode a stack with NBT, decode it, and compare the components you care about.

## 10. Next

- [Menus and dialogs](./menus-and-dialogs.md) — buttons and paged icons.
- [Messages](./messages.md) — localised names and lore.
- [Items API reference](../../api-reference/items.mdx) — every builder and codec.
