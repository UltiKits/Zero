---
title: "示例与配方"
description: "将 Zero 的命令、配置、UI、数据和运行时服务组合到插件中。"
---

这些 Paper 示例将 Zero 服务组合成常见的插件功能。需要构建文件时先看[快速开始](../getting-started/installation.md)，完整源码和资源请看[演示插件](./sample-plugin.md)。

| 目标 | 配方 |
| --- | --- |
| 不扫描整个插件就添加命令 | [插件入口与命令](#插件入口与命令) |
| 重载设置或修改间隔 | [配置与定时](#配置与定时) |
| 打开菜单、确认传送或收集输入 | [菜单与对话框](#菜单与对话框) |
| 本地化标题或保存物品 | [消息与物品](#消息与物品) |
| 保存余额、邮件和订单 | [仓库与事务](#仓库与事务) |
| 跟踪会话、加载数据或回到玩家上下文 | [玩家状态与后台工作](#玩家状态与后台工作) |

每个配方都是一个片段。把顶层公开类放入独立文件，把命令方法放在 `@Command` 类中，并在 `enable()` 前完成 builder 调用。示例假定相关服务、玩家、领域对象和回调已经存在。命令注解 `@Arg` 与消息值 `Arg` 属于不同包，同时使用时请写限定名称。服务器和仓库操作应在全局线程执行。部署到 Folia 前请阅读 [Folia 区域要求](../advanced/folia-and-regions.md)。

## 插件入口与命令

### 在现有 JavaPlugin 中接入 Zero

保留当前父类，只声明要交给 Zero 管理的命令和配置。普通 `JavaPlugin` 通过 `PaperPlatform.create(this)` 显式提供平台；也可以实现 `PlatformFactory` 后继续使用单参数构建器。本例假定插件 JAR 中已包含 `messages/en.yml`。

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

注册命令会初始化消息服务，UI 和数据存储则在首次使用时打开。要添加单个服务，可调用 `.component(ShopService.class)`。要发现整个包中的组件，可调用 `.scan("com.example.shop")`。[渐进式接入](../getting-started/progressive-adoption.md) 介绍了如何过渡到托管生命周期。

### 为命令添加带类型的参数和输入建议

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

输入建议方便玩家填写参数。请在执行命令时检查权限和参数值，扣款前先处理背包只能放下部分物品的情况。

### 限制命令的执行者

```java
@Subcommand("open")
public void open(Player player) { player.sendMessage("Welcome!"); }

@Subcommand("status")
public void status(CommandSender sender) { sender.sendMessage("Ready"); }

@Subcommand("maintenance")
public void maintenance(ConsoleCommandSender console) { console.sendMessage("Console only"); }
```

Zero 根据参数类型推断命令发送者，`@Sender` 可以省略。用 `@Arg("player")` 标记目标玩家，就能把目标与发送者区分开来。

### 选择附近的玩家或实体

```java
@Subcommand("near")
public void near(Player sender) {
    zero.selection()
            .playersNear(sender.getLocation(), 10)
            .filter(other -> !other.equals(sender))
            .forEach(other -> other.sendMessage("You are near " + sender.getName()));
}
```

要选取附近所有实体（包括玩家），可调用 `entitiesNear(...)`。快照固定的是引用列表。把结果交给工作线程之前，先复制 UUID 等不可变值。

### 用命令重置冷却时间

内置 `@Cooldown` 的提供器只返回冷却时长，无法单独重置某位玩家的冷却。若管理员需要清除单个计时器，可在命令类中维护计时器，并省略该路由上的 `@Cooldown`。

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

此例只使用同步路由。同一次运行期间，玩家重新连接后仍受冷却限制。对于长期运行的服务器，可定期删除过期条目，或将映射移到有明确保留期限的服务中。

## 配置与定时

### 在重载配置后更新派生值

首次读取文件后，用 `onBound()` 初始化派生值。每次重载成功后，`onReload()` 都能读到新值。下面几个示例也会用到这个模型。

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

校验失败时，模型沿用旧值。如果重载钩子抛出异常，模型的值已更新。编写钩子时，请避免依赖其他配置文件的重载顺序。

### 从配置读取冷却时间

在 `ZeroPlugin.configure` 中注册提供器。执行 `configure` 时还不能调用 `zero()`，因此让 lambda 在命令检查冷却时间时再读取模型。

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

下一次冷却检查使用重载后的值，单位为秒。若返回值小于或等于零，本次调用跳过检查。若提供器抛出异常，命令会被拒绝。

### 用配置调整任务周期

提供器接收正在激活的 `Zero` 实例，因此可以在插件的启用钩子执行前读取已绑定的配置。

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

通过显式声明或扫描注册配置和组件。周期必须为正数。直接指定负延迟会报错，延迟提供器返回负数则按零处理。`Zero.reload()` 会按新时间重启通过键绑定的任务。若提供器失败，原计划保持不变，重载报告会附上诊断信息。

### 在配置中使用带类型的集合

将下面的字段加入配置模型。YAML 写入器会把文件中缺失的集合写为列表。

```java
@Entry(path = "shop.featured")
private List<Material> featured = List.of(Material.DIAMOND);

@Entry(path = "shop.blocked-worlds")
private Set<String> blockedWorlds = Set.of("creative");
```

### 重启后保留运行时修改的设置

```java
ShopConfig config = zero.config(ShopConfig.class);
config.enabled(false);
config.save();
```

校验失败时不会写入文件，但 Java 代码对字段的修改仍留在内存中。要重新读取所有已绑定的模型、重载消息文件并刷新通过键绑定的定时任务，可调用 `reload()`。同时检查重载报告和服务器日志中的消息警告。

```java
ReloadReport report = zero.reload();
report.failures().forEach(failure -> zero.logger().warning(failure.format()));
```

### 通过 ConfigConverter 绑定 Location

转换器使用 `[world, 12, 64, -8]` 这样的四元素 YAML 序列保存世界名和坐标。若还需保存朝向，可再加入偏航角和俯仰角。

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

注册的转换器既能处理单个值，也能处理同类型的集合元素。遇到无效输入时抛出 `IllegalArgumentException`，绑定器就能报告文件和路径。可直接使用的内置类型见[配置指南](../guides/configuration.md)。

## 菜单与对话框

### 动态设置菜单标题

```java
Text title = Text.of(messages.key("shop.title"), Arg.string("name", player.getName()));
Menu menu = Menu.builder(title, 3)
        .button(13, Button.of(item, viewer -> viewer.sendMessage("Selected")))
        .build();
zero.ui().open(player, menu);
```

在消息文件中定义 `shop.title`，例如 `"<gold>Shop for <name>"`。这里的 `Arg` 指 `com.ultikits.zero.kernel.text.Arg`。菜单构建器接收 `Text`，不带参数的消息键可用 `Text.key(...)`。

### 无闪烁的分页菜单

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

`PagedMenu` 预留最后一行用于刷新导航按钮。用 `previous(slot, icon)` 和 `next(slot, icon)` 在这一行指定不同的槽位。页码越界时会自动调整到最近的有效页。空列表保留一个空页，只有一页时隐藏导航按钮。完整示例见 [ShopCommand.java](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/java/com/example/zerodemo/ShopCommand.java)。

### 关闭菜单时清理会话

```java
Menu menu = Menu.builder(Text.plain("Shop"), 6)
        .button(49, Button.of(closeIcon, viewer -> viewer.sendMessage("Closed")))
        .onClose(viewer -> sessions.remove(viewer.getUniqueId()))
        .build();
zero.ui().open(player, menu);
```

菜单真正关闭时只执行一次关闭回调，包括玩家退出和调用 `UiService.close` 的情况。关闭回调可能先于 `Button.of` 的动作执行。更新菜单或关闭插件不会触发此回调，若会话持有资源，还要在插件关闭时单独清理。

### 右键购买一整组

```java
Button buy = Button.of(icon, (viewer, click) -> {
    if (click == ClickKind.LEFT || click == ClickKind.RIGHT) {
        int amount = click == ClickKind.RIGHT ? icon.material().getMaxStackSize() : 1;
        shops.buy(viewer, icon.material(), amount);
    }
});
```

`shops.buy` 是插件实现的购买服务，应在其中重新检查价格、余额和背包容量。此示例忽略 Shift 点击、中键、双击等其他操作。若需要让背包保持打开，可使用 `Button.refresh`。

### 按行列放置按钮并绘制边框

```java
Menu menu = Menu.builder(Text.parsed("<dark_gray>Homes"), 3)
        .fillBorder(Items.builder(Material.GRAY_STAINED_GLASS_PANE).name(Text.plain(" ")).build())
        .button(1, 1, Items.builder(Material.RED_BED).name(Text.plain("base")).build(),
                viewer -> teleportHome(viewer, "base"))
        .build();
zero.ui().open(player, menu);
```

行列均从零开始计数，列号范围是 `0..8`。显式放置的按钮优先于填充按钮，外圈的 `fillBorder` 优先于 `fill`。两种填充方法使用的按钮都只刷新界面，不执行业务动作。

### 传送前确认

```java
Location destination = target.clone();
Confirm confirm = Confirm.builder(Text.plain("Teleport?"), Text.plain("You will leave the arena."))
        .onConfirm(viewer -> viewer.teleportAsync(destination))
        .build();
zero.ui().confirm(player, confirm);
```

克隆传送目标，以免原 `Location` 后续变化影响本次操作。若对话框打开期间权限或目标的有效性可能变化，应在回调中再次检查。

### 用表单收集不同类型的输入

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

返回的映射以字符串保存答案。开关产生 `"true"` 或 `"false"`，整数省略末尾的 `.0`，选择项返回选项 ID。必填文本为空时表单会重新打开。

## 消息与物品

### 为每位玩家选择语言

```java
Map<UUID, Locale> languages = new ConcurrentHashMap<>();
builder.localeResolver(audience -> {
    if (audience instanceof Player player) {
        return languages.getOrDefault(player.getUniqueId(), Locale.US);
    }
    return Locale.US;
});
```

将插件保存的玩家语言偏好写入映射。默认解析器使用客户端语言和 `localeFallback`。注册自定义解析器后，它会替代默认解析器。查询应尽量快，避免在渲染时执行 I/O。

### 在渲染时解析本地化文本

```java
ItemSpec icon = Items.builder(Material.EMERALD)
        .name(Text.of(messages.key("shop.price"), Arg.number("price", price)))
        .build();
ItemStack stack = zero.items().render(icon, player);
```

默认渲染器按查看者的语言解析文本，并使用插件自己的物品标记。以后可调用 `Items.read(stack, ItemMarker.forPlugin(zero.plugin()))` 读回快照。

### 向原版客户端发送主副标题

```java
messages.sendTitle(player, messages.key("shop.title"), messages.key("shop.subtitle"));

messages.sendTitle(
        player,
        Text.parsed("<gold>Sold!"),
        Text.parsed("+<price> coins", Arg.number("price", price)),
        Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500));
```

默认淡入 0.5 秒、停留 3 秒、淡出 1 秒。若副标题要留空，可传入 `Text.plain("")`。含占位符的模板用 `Text.parsed`，纯文本用 `Text.plain`。

### 持久化物品堆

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

将拥有者的 UUID 字符串作为 ID，就可以让每位玩家拥有一套装备。

```java
Repository<Kit, String> kits = zero.data(Kit.class);
String owner = player.getUniqueId().toString();
kits.save(new Kit(owner, stack));
ItemStack restored = kits.find(owner).orElseThrow().icon();
```

使用 `Items.encodeAll` 和 `Items.decodeAll` 保留背包顺序和空槽位。`Items.isEncoded` 会尝试解码单个物品堆，无法确认数据归属。

### 应用允许列表以外的数据组件

```java
ItemSpec prize = Items.builder(Material.EMERALD)
        .name(Text.parsed("<gold>Grand prize"))
        .data(DataComponentTypes.RARITY, ItemRarity.EPIC)
        .build();
```

通过 `data(...)` 设置的原始值会出现在渲染后的物品堆中，`Items.read` 读取的 JSON 快照会省略它们。若需要通过快照保存并还原受支持的值，可使用 `component(...)` 或 `flag(...)`。

## 仓库与事务

### 使用内部钱包实现经济系统

可以用自己的数据表管理余额，也可以在插件中接入 Vault 等外部服务。以最小货币单位存储整数金额，避免舍入误差。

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

修改余额时，请保存一个 ID 相同的新对象。仓库返回的实体仍与内存中的数据关联，原地修改可能导致索引过时。

### 向离线玩家投递邮件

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

将 `Zero` 注入托管的 `Listener`，在玩家加入时投递排队的邮件。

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

如果服务器在投递后、持久化前崩溃，邮件可能重复投递。涉及贵重奖励时，请为每次领取记录固定 ID，在发放前检查该 ID。

### 在事务中写入多张表并支持回滚

钱包表和邮件表属于同一数据存储。在全局线程上，用一个事务完成扣款和写入收据。这里的 `playerId` 是 UUID 字符串，`price` 是以最小货币单位表示的正数。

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

在回调中首次打开的表也会加入事务。回调抛出异常时，内存中的数据恢复到事务前的快照。提交会等待数据刷盘，期间若磁盘写入失败，文件间可能出现不一致。事务也无法撤销外部支付或收回已发送的消息。详见[持久化与恢复](../advanced/compatibility.md)。

### 根据范围或集合查找记录

这里使用[数据指南](../guides/data.md)中的 `Order` 实体。

```java
Repository<Order, String> orders = zero.data(Order.class);
List<Order> largeOrders = orders.query(
        Query.where("amount", Query.Op.GREATER_OR_EQUAL, 10)
                .and("item", Query.Op.IN, List.of("DIAMOND", "EMERALD"))
                .orderByDesc("amount"));
```

缺少等值条件的查询会扫描整张表。已存储的 `null` 不匹配任何范围运算符。`findFirst(query)` 遵守结果窗口限制，`exists(query)` 会忽略窗口并检查所有符合条件的记录。

## 玩家状态与后台工作

### 自动清理会话缓存

```java
@Component
public final class Sessions {
    @PlayerCache private final Set<UUID> active = new HashSet<>();

    public void start(Player player) { active.add(player.getUniqueId()); }
    public boolean active(Player player) { return active.contains(player.getUniqueId()); }
}
```

字段必须已初始化、可修改、非静态，且不能标记 `@Autowired`。组件存活期间应一直使用同一个集合。玩家退出时，Zero 会移除对应的 UUID。对于 `Map<UUID, ?>`，如果移除的值实现了 `AutoCloseable`，Zero 会将其关闭。对于 `Map<?, UUID>`，相同规则应用于移除的键。关闭失败时记录 `ZERO-4105`，并继续清理。

### 用子作用域管理每位玩家的状态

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

在 Paper 上，玩家退出时会关闭会话并释放节点。如果你手动移除条目，也要关闭移除的会话。在 Folia 上，若资源只能在全局线程上释放，请先检查事件所在的线程，再决定是否依赖自动清理。

### 从共享单价推导购物车总额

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

子作用域可以观察自身及祖先作用域中的信号。关闭子作用域后，数量和总额会被释放，根作用域中的价格仍然可用。若购物车需要跨多次操作保留，请在会话中持有子作用域，并在购物车过期时关闭它。

### 从配置推导服务器状态

在配置模型的首次绑定和重载钩子中更新信号。由副作用应用新值，各个重载命令便无需重复处理更新。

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

显式声明这两个类，或扫描它们所在的包。副作用立即执行，之后每当值变化时再次运行。重复写入相同的值不会触发执行。

### 加载数据时避免阻塞服务器

独立的文件 I/O 可以交给 `AsyncSignal`。此例读取插件自己的文本文件，每行一条公告。请在全局线程取得文件路径，避免在工作线程操作 Zero 仓库或访问实时服务器对象。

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

替换文件后，在全局线程调用 `refresh()`。刷新期间会保留上一次成功加载的值。被新任务取代的加载任务不会发布结果，关闭作用域也会停止结果投递。异常处理和资源释放见[响应式状态](../guides/signals.md)。

### 异步加载后回到玩家上下文

如果值只需要读取一次，并且必须回到玩家上下文，`ExecutionService` 比信号更直接。供应商在工作线程
运行；`thenOn(player, ...)` 在玩家所属上下文交付（Paper 主线程，或 Folia 玩家所在区域）。供应商不得
访问实时服务器状态；仓库和配置访问仍应在全局线程。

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

`executors.entity(player)` 会跟随玩家传送；玩家在动作执行前离开时跳过。`onError` 在产出上下文运行，
因此需要在错误处理中操作玩家时，必须显式用 `thenOn(player, ...)` 或
`executors.entity(player).execute(...)` 转交。`PlayerHandle#execute` 也可以，但它需要在全局线程解析
目标；在 Folia 区域处理器中应优先使用实时 `Player` 和 `executors.entity(player)`。完整约定见
[执行上下文](/docs/api-reference/execution)和[Folia 与区域调度](../advanced/folia-and-regions.md)。
