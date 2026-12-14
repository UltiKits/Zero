---
title: "Menus and dialogs"
description: "Build chest menus, refresh them in place, paginate lists and collect dialog input."
---

A menu is an immutable description: a title, a row count, and buttons keyed by slot. The platform
turns it into a chest inventory, cancels clicks, and routes a click to the button's action. A dialog
is the same idea for Paper's dialog API: a notice, a confirmation or a typed form.

This guide builds a shop menu, then a paginated list, then the three dialogs. It assumes you have
created an inventory with `Bukkit.createInventory` and listened to `InventoryClickEvent`; the point of
the slice is that you no longer write that listener yourself.

## 1. The inventory model

A chest menu has 1–6 rows. Each row has 9 slots, so a 3-row menu has 27 slots:

```text
slot:  0  1  2  3  4  5  6  7  8
       9 10 11 12 13 14 15 16 17
      18 19 20 21 22 23 24 25 26
```

- Slots are **0-based**, from `0` to `rows * 9 - 1`.
- `Menu.Builder.button(row, column, ...)` uses a **0-based** row and column too.
- A slot/row/column outside the menu throws `IllegalArgumentException` when you build it, not when a
  player clicks.

## 2. Build a menu

```java
Menu menu = Menu.builder(Text.parsed("<dark_gray>Shop"), 3)
        .button(13, Button.of(
                Items.builder(Material.EMERALD)
                        .name(Text.parsed("<green>Buy diamond"))
                        .lore(Text.plain("Price: 50 coins"))
                        .build(),
                p -> shops.buy(p, Material.DIAMOND, 1)))
        .fill(Items.builder(Material.GRAY_STAINED_GLASS_PANE)
                .name(Text.plain(" "))
                .build())
        .build();

zero.ui().open(player, menu);
```

| Builder | Meaning |
| --- | --- |
| `builder(Text title, int rows)` | Rows 1–6; the title is rendered per viewer |
| `button(slot, Button)` | Adds a button at a raw slot |
| `button(row, column, Button)` | 0-based row/column convenience |
| `button(row, column, ItemSpec, Consumer<Player>)` | Shortcut for a closing button |
| `fill(ItemSpec)` | Fills every empty slot with an inert button |
| `fillBorder(ItemSpec)` | Fills the outer ring |
| `onClose(Consumer<Player>)` | Runs once per session when the menu closes |
| `build()` | Freezes the menu |

`fill` and `fillBorder` are applied at `build()` and use `putIfAbsent`: an explicit button always
wins, whatever order you declared it in. Fill occupies every remaining slot; border occupies the
outer ring and wins over fill on that ring. Both are inert `Button.refresh` buttons: a click is
cancelled and keeps the menu open without doing anything.

## 3. Buttons and clicks

```java
Button close = Button.of(icon, player -> player.sendMessage("Bye"));
Button inspect = Button.of(icon, (player, kind) -> {
    if (kind == ClickKind.RIGHT) {
        shops.inspect(player);
    } else {
        shops.buy(player);
    }
});
Button refresh = Button.refresh(icon, player -> {
    // The menu stays open while this runs.
    zero.ui().update(player, buildMenu());
});
```

| Factory | On click |
| --- | --- |
| `Button.of(icon, Consumer<Player>)` | Cancels the click, closes the menu, then runs the action |
| `Button.of(icon, BiConsumer<Player, ClickKind>)` | Same, with the click kind |
| `Button.refresh(icon, Consumer<Player>)` | Keeps the menu open while the action runs |
| `Button.refresh(icon, BiConsumer<Player, ClickKind>)` | Same, with the click kind |

`ClickKind` is one of `LEFT`, `RIGHT`, `SHIFT_LEFT`, `SHIFT_RIGHT`, `MIDDLE`, `DOUBLE_CLICK` and
`OTHER`.

`Button.of` closing first is deliberate: the action can open another menu, run a command or show a
dialog without fighting the old session. `Button.refresh` does **not** re-render the menu by itself;
it keeps the session open so your action can call `UiService.update`. If you forget the update, the
player sees the old inventory.

Clicks in the player's own inventory are not routed; only clicks in the top inventory are. Shift
clicks are cancelled as well.

## 4. Open, update, close

`UiService` is the facade:

```java
zero.ui().open(player, menu);      // opens or replaces the current menu
zero.ui().update(player, menu);    // re-renders the open menu in place
zero.ui().close(player);           // closes the current session
boolean open = zero.ui().isOpen(player);
Optional<Menu> current = zero.ui().current(player);
```

`update` re-renders only when the new menu has the **same row count** as the open one. Otherwise it
closes and reopens. This is a limitation of the inventory menu: an inventory's size is fixed when it
is created, so a row change needs a new inventory. A same-size update preserves the displayed title. Call `open`
explicitly to show a new title, and expect the previous session’s close hook to run. Build the menu with a stable row count if you want in-place
refreshes.

`open` on a player with an existing session closes the old session first and calls its `onClose`; an
`update` does not. Use `open` when the player moves to a different screen, and `update` for a
refresh of the same screen.

## 5. Close hooks and sessions

```java
Menu menu = Menu.builder(Text.plain("Shop"), 3)
        .onClose(p -> shops.release(p))
        .build();
```

- `onClose` runs once per session, when the inventory closes, the player quits, or `close(player)` is
  called.
- It does **not** run for `update`, and it does not run when the plugin shuts down (the backend drops
  sessions without a close notification). Do not rely on it for persistence at shutdown; use a
  component's `@PreDestroy` for that.
- A session is bound to the player. If the player opens another menu with `open`, the previous
  session closes and its hook runs.
- `UiService.current(player)` returns the last menu value opened or updated by this backend.
  With no session, `update` opens a menu. Check the current session before a delayed refresh.

## 6. Pagination

`PagedMenu` builds a menu per page and updates in place, so navigation does not flash the inventory:

```java
PagedMenu<Kit> kits = PagedMenu.builder(Text.parsed("<dark_gray>Kits"), 6, kitList)
        .icon(kit -> Items.builder(kit.icon())
                .name(Text.plain(kit.name()))
                .lore(Text.plain("Click to claim"))
                .build())
        .onSelect((p, kit) -> shops.give(p, kit))
        .onClose(p -> shops.release(p))
        .build();

kits.open(zero.ui(), player, 0);
```

| Member | Meaning |
| --- | --- |
| `builder(title, rows, entries)` | Rows 2–6; the last row is navigation |
| `pages()` | At least one, even when the list is empty |
| `pageSize()` | `(rows - 1) * 9` |
| `view(page, ui)` | Builds the immutable menu for one page |
| `open(ui, player, page)` | Opens a page; the page is clamped |
| `Builder.icon(Function<T, ItemSpec>)` | Required entry renderer |
| `Builder.onSelect(BiConsumer<Player, T>)` | Runs after the menu closes |
| `Builder.previous(slot, icon)` / `next(slot, icon)` | Override the navigation slots |
| `Builder.onClose(Consumer<Player>)` | Passed to every page |

Default navigation is the first and last slot of the last row. A page number outside the range is
clamped; a single-page menu has no navigation. `onSelect` closes the menu first, like `Button.of`.
`onClose` runs once for the whole paged session, not once per page.

If you need a footer that is not navigation, put it in the content rows and override the navigation
slots. Choose distinct navigation slots in the last row.

## 7. Dialogs

Dialogs are Paper UI, not inventories. They are useful for confirmation and text input:

```java
zero.ui().notice(player, new Notice(Text.parsed("<green>Saved.")));

Confirm confirm = Confirm.builder(
                Text.plain("Teleport?"),
                Text.plain("This costs 10 coins."))
        .labels(Text.plain("Teleport"), Text.plain("Cancel"))
        .onConfirm(p -> shops.teleport(p))
        .onCancel(p -> {})
        .build();
zero.ui().confirm(player, confirm);
```

`Notice` is a record around a `Text`; `Notice.plain("...")` is the shortcut. `Confirm` has
`title`, `body`, `confirmLabel`, `cancelLabel`, `onConfirm` and `onCancel`; the default labels are
English, so pass localised `Text` if your server is not English.

### Forms

```java
Form form = Form.builder(Text.plain("Create kit"))
        .text("name", Text.plain("Kit name"), true)
        .toggle("enabled", Text.plain("Enabled"), true)
        .number("amount", Text.plain("Amount"), 1, 64, 1, 8)
        .choice("type", Text.plain("Type"),
                List.of(new Form.Option("basic", Text.plain("Basic")),
                        new Form.Option("vip", Text.plain("VIP"))),
                "basic")
        .onSubmit(answers -> shops.createKit(answers))
        .onCancel(p -> p.sendMessage("Cancelled."))
        .build();
zero.ui().form(player, form);
```

| Builder | Answer shape |
| --- | --- |
| `text(key, label, required[, initial])` | `String` |
| `toggle(key, label, initial)` | `"true"` / `"false"` |
| `number(key, label, min, max, step, initial)` | Decimal text |
| `choice(key, label, options, initial)` | Option id |

Answers arrive as `Map<String, String>`. A blank required field re-prompts instead of cancelling.
`onCancel` runs for the cancel button. Parse the answers for your domain. Use `Double.parseDouble` for
number inputs with fractional steps and check their range before use.

## 8. Threading

On Paper, call `UiService` on the main thread. Inventory callbacks execute on the event
delivery thread. A slow action blocks the server; move blocking work to
an async task and apply the result back with `scheduler.sync`.

The backend cancels inventory clicks for its own menus, removes the session on quit and releases
sessions at shutdown. Do not keep a `Player` reference in a long-lived field; the session map is the
only place that needs it.

## 9. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| `IllegalArgumentException` building a menu | Slot/row/column outside `rows*9` | Check the 0-based indices |
| Menu does not refresh | Used `Button.refresh` but never called `update` | Call `UiService.update` in the action |
| Title does not change | Inventory titles are fixed | Reopen with `open` |
| Refresh reopens the menu | Row count changed | Keep the row count stable |
| `onClose` never ran | Plugin shutdown does not notify | Persist in `@PreDestroy`, not in `onClose` |
| Every slot is a gray pane | The displayed menu has no explicit buttons | Check the menu instance and slot numbers. Fill order is independent of explicit buttons |
| Click does nothing | The slot has no button, or the click was in the player inventory | Add a button; only the top inventory is routed |

## 10. How to verify it

1. Open the menu, click every button, and confirm the click is cancelled by the server.
2. Right-click a button with a `BiConsumer` and check the `ClickKind`.
3. Run an action that calls `update`; the inventory must not close.
4. Change the row count and update; the menu reopens.
5. Close with Escape, quit the server and run the plugin's shutdown; only the first two should call
   `onClose`.
6. Page through an empty, a one-page and a multi-page paged menu.
7. Submit a form with a blank required field; it must re-prompt.
8. Before enabling this feature on [Folia](../advanced/folia-and-regions.md), check the event
   thread and player ownership. The backend handles inventory events on their delivery thread.

## 11. Next

- [Items](./items.md) — icons and localised lore.
- [Scheduling](./scheduling.md) — async work behind a click.
- [UI API reference](../../api-reference/ui.mdx) — every builder and dialog type.
