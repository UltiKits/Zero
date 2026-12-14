---
title: "菜单与对话框"
description: "构建箱子菜单、分页列表和 Paper 对话框，并理解会话与线程约束。"
---

菜单是不可变描述，包含标题、行数和按槽位索引的按钮。平台会将它转成箱子容器、取消点击并把点击路由到按钮操作。对话框使用 Paper 对话框 API，形式包括通知、确认和带类型的表单。

本指南会构建商店菜单、分页列表和三类对话框。假设你曾用 `Bukkit.createInventory` 创建背包，并监听 `InventoryClickEvent`。使用本功能后无需自行编写点击监听器。

## 1. 背包模型

箱子菜单有 1 至 6 行，每行 9 个槽位，因此 3 行菜单有 27 个槽位：

```text
slot:  0  1  2  3  4  5  6  7  8
       9 10 11 12 13 14 15 16 17
      18 19 20 21 22 23 24 25 26
```

- 槽位从 `0` 开始，范围为 `0` 到 `rows * 9 - 1`。
- `Menu.Builder.button(row, column, ...)` 的行和列也从 `0` 开始。
- 槽位、行或列超出菜单范围时，构建菜单会立即抛出 `IllegalArgumentException`，而不是等玩家点击。

## 2. 构建菜单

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

| Builder | 含义 |
| --- | --- |
| `builder(Text title, int rows)` | 行数为 1 至 6，标题会按查看者渲染 |
| `button(slot, Button)` | 在原始槽位添加按钮 |
| `button(row, column, Button)` | 使用从 0 开始的行列坐标 |
| `button(row, column, ItemSpec, Consumer<Player>)` | 创建点击后关闭菜单的按钮 |
| `fill(ItemSpec)` | 为每个空槽位添加无操作按钮 |
| `fillBorder(ItemSpec)` | 填充最外圈 |
| `onClose(Consumer<Player>)` | 每个菜单会话关闭时调用一次 |
| `build()` | 冻结菜单描述 |

`fill` 和 `fillBorder` 在 `build()` 时生效，并通过 `putIfAbsent` 填充。无论声明顺序如何，显式按钮始终优先。`fill` 占据所有剩余槽位，`fillBorder` 占据外圈并优先于外圈上的 fill。两者都会创建无操作的 `Button.refresh`，点击会被取消且菜单保持打开。

## 3. 按钮与点击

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

| 工厂 | 点击后的行为 |
| --- | --- |
| `Button.of(icon, Consumer<Player>)` | 取消点击、关闭菜单，然后执行操作 |
| `Button.of(icon, BiConsumer<Player, ClickKind>)` | 同上，并传入点击类型 |
| `Button.refresh(icon, Consumer<Player>)` | 执行操作时保持菜单打开 |
| `Button.refresh(icon, BiConsumer<Player, ClickKind>)` | 同上，并传入点击类型 |

`ClickKind` 包含 `LEFT`、`RIGHT`、`SHIFT_LEFT`、`SHIFT_RIGHT`、`MIDDLE`、`DOUBLE_CLICK` 和 `OTHER`。

`Button.of` 会先关闭菜单，这样操作就能打开另一个菜单、执行命令或显示对话框，不会与旧会话冲突。`Button.refresh` 不会自动重新渲染菜单，它只会保持会话打开，让操作调用 `UiService.update`。忘记更新时，玩家仍会看到旧背包。

玩家自己背包中的点击不会路由，只有顶部菜单中的点击会路由。Shift 点击也会取消。

## 4. 打开、更新和关闭

`UiService` 是菜单操作入口：

```java
zero.ui().open(player, menu);      // opens or replaces the current menu
zero.ui().update(player, menu);    // re-renders the open menu in place
zero.ui().close(player);           // closes the current session
boolean open = zero.ui().isOpen(player);
Optional<Menu> current = zero.ui().current(player);
```

只有新旧菜单**行数相同**时，`update` 才会原位重新渲染。行数变化时会关闭并重新打开，因为背包大小在创建后固定。相同行数的更新会保留当前标题。要显示新标题，请显式调用 `open`，并注意旧会话的关闭钩子会执行。需要原位刷新的菜单应保持行数不变。

玩家已有会话时，`open` 会先关闭旧菜单并调用 `onClose`；`update` 不会。切换屏幕时用 `open`，刷新同一屏幕时用 `update`。

## 5. 关闭钩子与会话

```java
Menu menu = Menu.builder(Text.plain("Shop"), 3)
        .onClose(p -> shops.release(p))
        .build();
```

- `onClose` 每个会话调用一次。关闭背包、玩家离线或调用 `close(player)` 时都会触发。
- `update` 不触发它。插件关闭时后端会直接丢弃会话，不会发送关闭通知。不要在关闭钩子中持久化关服数据，使用组件的 `@PreDestroy`。
- 会话与玩家绑定。玩家通过 `open` 打开另一个菜单时，旧会话会关闭并调用钩子。
- `UiService.current(player)` 返回后端最近打开或更新的菜单值。没有会话时，`update` 会直接打开菜单。延迟刷新前先检查当前会话。

## 6. 分页

`PagedMenu` 为每页构建菜单并原位更新，翻页时不会闪烁或关闭背包：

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

| 成员 | 含义 |
| --- | --- |
| `builder(title, rows, entries)` | 行数为 2 至 6，最后一行用于导航 |
| `pages()` | 至少为一页，即使列表为空 |
| `pageSize()` | `(rows - 1) * 9` |
| `view(page, ui)` | 构建某页的不可变菜单 |
| `open(ui, player, page)` | 打开指定页，页号会被限制在有效范围内 |
| `Builder.icon(Function<T, ItemSpec>)` | 必填的条目 renderer |
| `Builder.onSelect(BiConsumer<Player, T>)` | 菜单关闭后调用 |
| `Builder.previous(slot, icon)` / `next(slot, icon)` | 覆盖导航槽位 |
| `Builder.onClose(Consumer<Player>)` | 应用于所有页面 |

默认导航位于最后一行的首尾槽位。页号超出范围时会被限制到有效范围；只有一页时没有导航。`onSelect` 与 `Button.of` 相同，会先关闭菜单。整个分页会话只调用一次 `onClose`，不会每页调用一次。

需要非导航页脚时，把它放在内容行，并覆盖导航槽位。请为最后一行选择互不冲突的导航位。

## 7. 对话框

对话框是 Paper UI，不是背包菜单，适用于确认和文本输入：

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

`Notice` 是包含 `Text` 的 record，`Notice.plain("...")` 是便捷方法。`Confirm` 提供 `title`、`body`、`confirmLabel`、`cancelLabel`、`onConfirm` 和 `onCancel`。默认标签为英文，其他语言的服务端应传入本地化 `Text`。

### 表单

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

| Builder | 回答格式 |
| --- | --- |
| `text(key, label, required[, initial])` | `String` |
| `toggle(key, label, initial)` | `"true"` / `"false"` |
| `number(key, label, min, max, step, initial)` | 十进制文本 |
| `choice(key, label, options, initial)` | 选项 ID |

回答以 `Map<String, String>` 传入。必填字段为空时会重新提示，不会取消。只有点击取消按钮时才会调用 `onCancel`。请根据领域类型解析回答。步长允许小数时使用 `Double.parseDouble`，并在使用前检查范围。

## 8. 线程

Paper 上应在主线程调用 `UiService`。背包回调在事件分发线程执行。耗时操作会阻塞服务端，应移到异步任务，再使用 `scheduler.sync` 回到对应线程应用结果。

后端会取消自身菜单的背包点击、在玩家离线时移除会话，并在关闭时释放会话。不要在长期存活的字段中持有 `Player` 引用，会话映射是唯一需要保存它的地方。

## 9. 常见错误

| 现象 | 原因 | 修复 |
| --- | --- | --- |
| 构建菜单时抛出 `IllegalArgumentException` | 槽位、行或列超出 `rows*9` | 检查从 0 开始的索引 |
| 菜单没有刷新 | 调用了 `Button.refresh`，但没有调用 `update` | 在操作中调用 `UiService.update` |
| 标题没有变化 | 背包标题固定 | 使用 `open` 重新打开 |
| 刷新导致菜单重新打开 | 行数变化 | 保持行数不变 |
| `onClose` 未运行 | 插件关闭时不会通知 | 在 `@PreDestroy` 持久化，不要依赖 `onClose` |
| 所有槽位都是灰色玻璃板 | 当前菜单没有显式按钮 | 检查菜单实例和槽位；填充顺序不影响显式按钮 |
| 点击没有反应 | 槽位没有按钮，或点击发生在玩家背包中 | 添加按钮；只有顶部菜单会路由点击 |

## 10. 验证

1. 打开菜单并点击每个按钮，确认服务端取消点击。
2. 使用 `BiConsumer` 右键按钮并检查 `ClickKind`。
3. 执行会调用 `update` 的操作，确认背包没有关闭。
4. 改变行数后更新，确认菜单会重新打开。
5. 按 Escape、离开服务端和关闭插件。只有前两种情况应调用 `onClose`。
6. 分别翻阅空列表、单页和多页菜单。
7. 提交必填字段为空的表单，确认它重新提示。
8. 在[Folia](../advanced/folia-and-regions.md)上启用前，检查事件线程和玩家归属。后端会在事件分发线程处理背包事件。

## 11. 后续阅读

- [物品](./items.md)：图标和本地化描述。
- [调度与监听器](./scheduling.md)：点击背后的异步操作。
- [UI API 参考](../../api-reference/ui.mdx)：完整 builder 和对话框类型。
