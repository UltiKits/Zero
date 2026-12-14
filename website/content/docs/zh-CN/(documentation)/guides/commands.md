---
title: "命令"
description: "使用注解声明命令路由、参数、权限、冷却、并发限制和异步执行。"
---

在 Java 类上标注 `@Command`，并用 `@Subcommand` 标记 public 方法。Zero 会在启动时编译路由并注册到命令映射中。为避免名称冲突，不要在 `plugin.yml` 再声明这些命令根。

本指南从最简单的 `/shop` 命令逐步扩展到完整命令，包括类型化参数、权限、冷却、异步工作和自动生成帮助。假设你了解如何创建 Paper 插件、`CommandSender` 和普通 Java 类。

## 1. 最小的可用命令

```java
@Command(name = "shop", description = "Open the shop")
public final class ShopCommand {

    @Subcommand("")
    public void root(Player player) {
        player.sendMessage("Welcome to the shop.");
    }
}
```

这里有三件事会自动完成：

1. **发现**：`ZeroPlugin` 扫描插件主类所在包，找到带有 `@Command` 的 `ShopCommand`。
2. **编译**：每个 `@Subcommand` 方法都成为一条路由。空路由 `""` 是命令根，因此 `/shop` 会调用 `root`。
3. **注入**：命令类由容器创建，构造器可以接收组件、服务、`Zero`、`Messages`、`Scheduler` 和其他已注册对象。

命令类不需要标记 `@Component`。`@Command` 已足够，命令仍可使用构造器注入。

手动管理生命周期时，使用 `Zero.builder(this, PaperPlatform.create(this)).command(ShopCommand.class).enable()`。使用 `ZeroPlugin` 时，在 `configure` 中调用 `builder.command(...)` 或 `builder.scan("com.example.commands")`，以声明默认包之外的类。

## 2. 路由是一种小型语法

`@Subcommand` 的值由字面量和参数 token 组成：

```java
@Subcommand("buy <item> [amount]")
```

| Token | 含义 | 示例 |
| --- | --- | --- |
| `buy` | 字面量，匹配时忽略大小写 | `/shop buy` |
| `<item>` | 必填参数 | 必须提供 |
| `[amount]` | 可选参数 | 可以省略 |
| `<item...>` | 贪婪参数，消费该行剩余内容 | `diamond sword` |
| `[item...]` | 贪婪可选参数 | 可以为空 |
| `""` | 命令根路由 | `/shop` |

容易出错的规则：

- 字面量通常使用小写。编译器仅接受 ASCII 字母、数字、`_` 和 `-`，并将命令根转为小写。token 内不能有空格。
- 普通可选参数必须设置默认值。`[amount]` 未指定 `defaultValue = "1"` 时会导致声明错误。贪婪可选参数 `[item...]` 可以为空，不需要默认值。默认值使用相同参数解析器。
- 贪婪参数必须是最后一个 token，Java 类型必须为 `String[]`、`List` 或 `Text`。
- 非贪婪参数不能使用贪婪类型。`String[] item` 必须写成 `item...`。
- 参数后不能再有字面量，`buy <item> extra` 无效，应把字面量放在参数前。
- 可选参数后不能再跟必填参数，`[amount] <item>` 无效。
- 同一路由内参数名必须唯一。
- 路由路径必须唯一。路径由字面量序列决定，因此 `buy <item>` 与 `buy <item> [amount]` 都编译为 `buy`，应只声明一条路由并给参数设置默认值。
- 路由方法必须声明为 `public`，不能是 `static`，并且必须返回 `void`。编译器会报告所有违规项，不会留到运行时才失败。

编译器会在注册任何内容前校验整个类。一条路由写错会导致激活时聚合报错，不会留下半个命令。

## 3. 谁执行了命令

类型为 `CommandSender` 子类型且没有标注 `@Arg` 的参数会被识别为发送者：

```java
@Subcommand("buy <item>")
public void buy(Player player, @Arg("item") Material item) { ... }
```

| 参数类型 | 路由适用对象 |
| --- | --- |
| `Player` | 仅玩家 |
| `ConsoleCommandSender` | 仅控制台 |
| `CommandSender` | 任何发送者 |
| 其他 `CommandSender` 子类型 | 通过 `isInstance` 检查 |

可选注解 `@Sender` 用于显式标识发送者。使用 `@Arg("target") Player target` 按名称绑定在线玩家。`@Sender` 和 `@Arg` 应放在不同参数上。

特殊参数 `CommandContext` 可获取调用细节：

```java
@Subcommand("buy <item>")
public void buy(CommandContext context, @Arg("item") Material item) {
    CommandSender sender = context.sender();
    Player player = context.player();      // null for the console
    String label = context.label();        // "shop" or the alias used
    String route = context.route();        // "buy"
}
```

需要原始输入或 label 时使用 `CommandContext`，常见情况直接声明 `Player` 或 `CommandSender`。

## 4. 参数、默认值和补全

### 内置类型

| Java 类型 | 接受的输入 | 说明 |
| --- | --- | --- |
| `String` | 任意 token | |
| `int`、`long`、`double`、`float` | 数值 | 无效输入是绑定错误，不会导致崩溃 |
| `boolean` | `true`/`false`、`on`/`off`、`yes`/`no`、`1`/`0` | 忽略大小写 |
| enum | 常量名 | 忽略大小写 |
| `UUID` | UUID 文本 | |
| `Player` | 在线玩家名 | 玩家离线时失败 |
| `OfflinePlayer` | 名称 | 使用 Bukkit 名称查询。UUID 输入应声明为 `UUID` |
| `World` | 已加载世界名 | |
| `Material` | Bukkit 材质名 | 无效名称会报错 |
| `NamespacedKey` | `namespace:key` | |
| `Duration` | `100ms`、`30s`、`5m`、`2h`、`3d` | 每个 token 只能有一个单位，不支持 `1h30m` |
| `Ticks` | `20t` 或 `20` | Minecraft tick，每秒 20 tick |
| `Text` | 贪婪文本 | 必须声明 `...` |
| `String[]`、`List` | 贪婪文本 | 必须声明 `...` |

### 默认值与可选参数

```java
@Subcommand("buy <item> [amount]")
public void buy(Player player,
                @Arg(value = "item", suggest = "materials") Material item,
                @Arg(value = "amount", defaultValue = "1") int amount) {
    ...
}
```

省略参数时，解析器会收到 `defaultValue` 中的源文本。数值默认值写成 `"1"`，枚举默认值写常量名。默认值无法解析时，发送者省略参数会发生绑定错误。未设置默认值则在激活时被发现。

### 建议与补全

`@Arg(suggest = "...")` 为 tab completion 指定数据来源：

- `players`：在线玩家名。
- `worlds`：已加载世界名。
- `materials`：材质名。
- `booleans`：`true` 与 `false`。
- 通过 `builder.suggestion("homes", provider)` 注册的 key。

```java
builder.suggestion("homes", (sender, prefix) ->
        homes.names(sender).stream()
                .filter(name -> name.regionMatches(true, 0, prefix, 0, prefix.length()))
                .toList());
```

provider 会收到发送者及其已输入的前缀，因此可以按权限生成结果。Zero 之后还会按忽略大小写的前缀过滤。

### 自定义参数类型

实现 `ArgumentType<T>` 并注册一次：

```java
builder.argument(Money.class, Money::parse);
```

```java
@Subcommand("pay <target> <amount>")
public void pay(@Sender Player sender,
                @Arg(value = "target", suggest = "players") Player target,
                @Arg("amount") Money amount) { ... }
```

`parse` 每次接收一个 token。解析失败时抛出异常即可拒绝输入，命令层会将其转为绑定错误并且不调用方法。自定义解析器也会用于 `defaultValue`。

## 5. 权限与管理员

```java
@Command(name = "shop", permission = "shop.use", description = "Buy and sell")
public final class ShopCommand {

    @Subcommand(value = "reload", permission = "shop.admin", requireOp = true)
    public void reload(CommandSender sender) { ... }
}
```

- 命令根权限适用于没有单独声明权限的路由。
- 路由权限会**替换**命令根权限，不会叠加。
- `requireOp = true` 除权限外还要求 OP。若命令根要求 OP，任何路由都不能取消这个要求。
- 帮助和补全会隐藏发送者不能使用的路由。没有 `shop.admin` 的玩家不会看到 `/shop reload`。
- 每个方法只声明一个发送者参数。仅玩家可用时写 `Player`，同时允许控制台时写 `CommandSender`。

## 6. 完整命令类

这个示例预览订单并提供管理员重载路由。回复前会校验数量。将文件放在插件包中，并让 package 声明位于 imports 前：

```java
import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Cooldown;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

@Command(name = "shop", permission = "shop.use", description = "Preview an order")
public final class ShopCommand {
    private final Zero zero;

    public ShopCommand(Zero zero) {
        this.zero = zero;
    }

    @Subcommand("buy <item> [amount]")
    @Cooldown(3)
    public void buy(Player player,
                    @Arg(value = "item", suggest = "materials") Material item,
                    @Arg(value = "amount", defaultValue = "1") int amount) {
        if (!item.isItem() || amount < 1 || amount > 64) {
            player.sendMessage("Choose an item and a quantity from 1 to 64.");
            return;
        }
        player.sendMessage("Preview: " + amount + " x " + item.name());
    }

    @Subcommand(value = "reload", permission = "shop.admin", requireOp = true)
    public void reload(CommandSender sender) {
        var report = zero.reload();
        sender.sendMessage("Reloaded " + report.configs() + " configs. Failures: "
                + report.failures().size());
        report.failures().forEach(d -> zero.logger().warning(d.format()));
    }
}
```

给测试玩家授予 `shop.use`。没有命令根方法时，`/shop` 会显示自动生成的帮助。重载路由同时要求 `shop.admin` 和 OP。实际购买涉及订单和余额，请看[数据](./data.md)。

## 7. 冷却

```java
@Subcommand("buy <item>")
@Cooldown(3)   // three seconds
public void buy(Player player, @Arg("item") Material item) { ... }
```

- 冷却按发送者、命令和路由分别计算。
- 参数绑定成功后、调用方法前开始计时。解析错误不消耗冷却，但方法里的业务拒绝仍会消耗。
- 拒绝调用时会发送带有 `seconds` 占位符的 `command.cooldown`。
- `@Cooldown(0)` 和负数无效。可使用 `@Cooldown(key = "...")` 绑定可配置时长：

```java
@Subcommand("buy <item>")
@Cooldown(key = "shop.buy-cooldown")
public void buy(Player player, @Arg("item") Material item) { ... }
```

```java
@Override
protected void onZeroEnabled(Zero zero) {
    this.config = zero.config(ShopConfig.class);
}

@Override
protected void configure(ZeroBuilder builder) {
    builder.cooldown("shop.buy-cooldown", () -> config.buyCooldownSeconds());
}
```

`config` 是插件中的 `ShopConfig` 字段，`buyCooldownSeconds()` 是插件提供的取值方法。Zero 在**每次检查冷却时**都会调用提供器，因此重载后新值立即生效。小于等于零的值会禁用本次冷却。`onZeroEnabled` 在绑定完成后、命令运行前设置字段。

## 8. 并发使用限制

`@UsageLimit` 会阻止任务执行期间再次调用：

```java
@Subcommand("rebuild")
@UsageLimit(UsageLimit.Scope.SENDER)   // one per sender
public void rebuild(CommandSender sender) { ... }

@Subcommand("recount")
@UsageLimit(UsageLimit.Scope.ALL)      // one across every sender
public void recount(CommandSender sender) { ... }
```

拒绝时会立即发送 `command.busy`，不会排队。它适用于不能重复执行的昂贵操作，不是通用锁。保护会在 `finally` 中释放，所以命令抛错也不会永久卡住。

## 9. 异步命令

Paper 上的同步路由运行在服务端线程。处理导出等阻塞操作时，先注入 `Scheduler` 和 `Messages`，在服务端线程准备不可变数据，再交给工作线程处理。下面的 `@Async` 路由运行在工作线程上，`writeCsv()` 只访问事先准备好的数据副本。

```java
@Subcommand("export")
@Async
public void export(@Sender CommandSender sender) {
    Path file = writeCsv();                        // safe: blocks; no server state
    scheduler.sync(() -> messages.send(sender, Text.plain("Wrote " + file)));
}
```

- 异步工作开始前会向执行者发送 `command.processing`。
- 参数在异步任务开始前已完成绑定，因此方法体中已有类型化参数。
- 失败会记录 `ZERO-1106`，并在**服务端线程**向执行者发送 `command.error`。
- 不要在异步代码中调用 `world.setBlock`、`player.getInventory()`、UI 或 Selection。使用 `scheduler.sync(...)` 执行 Paper 操作。在 [Folia](../advanced/folia-and-regions.md) 上它只会切到全局线程，仍须遵守玩家和区域归属要求。

## 10. 帮助、补全和错误回执

- `/shop` 未带路由时会显示自动生成的帮助。
- `/shop help` 也会显示帮助，除非声明了自己的 `help` 路由；显式路由优先。
- 帮助会按权限、OP 状态和发送者类型过滤。
- Tab completion 会根据当前片段列出字面量和建议，并隐藏不可用路由。
- 参数绑定失败会发送带代码和简短消息的 `command.error`，不会作为方法执行失败记录。
- 命令方法抛出的异常会记录为 `ZERO-1106` 并发送 `command.error`。

可覆盖消息目录的路径和占位符见[兼容性政策](../advanced/compatibility.md)。

## 11. 内部执行顺序

激活时，Zero 会合并显式声明与扫描类，并通过容器构造命令实例。安装器先编译路由并检查名称冲突，再把命令根注册到命令映射。关闭 Zero 后，命令根会被禁用。

调用流程如下：

```text
/… → 路由匹配 → 发送者/OP/权限检查 → 参数绑定
   → 获取使用限制 → 检查冷却 → 调用方法 → 释放限制
```

因此权限失败、参数绑定失败和并发占用都不会消耗冷却。

## 12. 常见错误

| 现象 | 原因 | 修复 |
| --- | --- | --- |
| `ZERO-1101` 路由重复 | 两个方法编译到相同路径 | 重命名或合并路由 |
| `ZERO-1102` 子命令非 public | 方法为 private 或 protected | 改成 `public` |
| `ZERO-1103` 参数无法解析 | 用户输入错误或默认值无法解析 | 修复输入、类型或默认值 |
| `ZERO-1104` 发送者不匹配 | 控制台调用了玩家专属路由 | 仅玩家路由使用 `Player` |
| `ZERO-1105` 权限不足 | 缺少权限或 OP | 授权或调整路由 |
| `ZERO-1106` 执行失败 | 方法抛错 | 查看日志中的 cause |
| 命令无响应 | 类没有声明或发现 | 注册类或扫描对应包 |
| 可选参数在激活时报错 | 缺少 `defaultValue` | 添加默认值 |
| 贪婪参数声明失败 | 类型错误或缺少 `...` | 使用 `String[]`、`List` 或 `Text` 并声明 `...` |
| 激活时报告未知建议 key | 没有匹配 provider | 调用 `builder.suggestion` 注册 |

## 13. 验证

发布前检查以下情况：

1. 运行 `/shop`、`/shop help`、`/shop buy diamond`、`/shop buy diamond 3` 和 `/shop buy`。
2. 分别作为玩家和控制台测试每段的 tab completion。
3. 分别有无权限运行命令，并以非 OP 和 OP 测试 `reload`。
4. 连续触发两次冷却并检查 `seconds` 值。
5. 添加异步路由后，确认回执在主线程到达。
6. 重启服务端测试命令树变更。`zero.reload()` 不会改变命令树。

在 JUnit 中直接测试命令背后的服务。命令方法应是薄适配层，参数检查可单独测试，业务规则放在无需服务端即可调用的组件中。需要集成测试时，可用 MockBukkit 启用插件并 dispatch 命令，测试数量保持少而聚焦于接线行为。

## 14. 后续阅读

- [消息](./messages.md)：命令发送的 `Text` 内容。
- [配置](./configuration.md)：YAML 中的权限名和冷却周期。
- [菜单与对话框](./menus-and-dialogs.md)：为商店添加界面。
- [命令 API 参考](../../api-reference/commands.mdx)：完整元素列表。
