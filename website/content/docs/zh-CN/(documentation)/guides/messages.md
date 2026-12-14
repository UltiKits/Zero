---
title: "消息与语言"
description: "使用按语言组织的 MiniMessage 目录渲染消息，并安全处理占位符和回退。"
---

为每条消息指定点分隔 key，并为各语言提供 MiniMessage 模板。注入 `com.ultikits.zero.api.text.Messages`，即可为玩家渲染模板。本指南中的字面文本类型和具名参数来自 `com.ultikits.zero.kernel.text.Text` 与 `com.ultikits.zero.kernel.text.Arg`。

## 1. 消息目录

内置 backend 会读取插件数据目录中的文件。UltiShop 可在 `plugins/UltiShop/messages/en.yml` 中添加：

```yaml
shop:
  bought: "<green>Bought <white><item></white> for <gold><price></gold>."
  sold: "<green>Sold <white><item></white>."
  balance: "<gray>Your balance: <gold><amount></gold>."
  title: "<gradient:#ffd700:#ff8c00>UltiShop"
  subtitle: "Choose an item"
  hint: "Use /shop help"
  announcement: "The shop is open!"
  price: "<gold><price></gold>"
```

为中文客户端添加 `plugins/UltiShop/messages/zh.yml`。未提供的路径会回退到英文：

```yaml
shop:
  bought: "<green>已购买 <white><item></white>，花费 <gold><price></gold>。"
  title: "<gold>商店"
```

如果目录打包在 `src/main/resources/messages`，必须在任何服务读取消息之前将其解压。在 `ZeroPlugin` 中，可在主类添加如下辅助方法和 hook。文件已存在时不会覆盖管理员修改。手动管理生命周期时，在 `builder.enable()` 前调用该方法：

```java
@Override
protected void configure(ZeroBuilder builder) {
    installCatalog("messages/en.yml");
    installCatalog("messages/zh.yml");
}

private void installCatalog(String path) {
    if (!new java.io.File(getDataFolder(), path).exists()) {
        saveResource(path, false);
    }
}
```

目录默认名为 `messages`，可以使用 `builder.messages("lang")` 修改。文件名是语言标签，例如 `en.yml`、`en_us.yml`、`zh_cn.yml`、`de-de.yml`。下划线会规范为连字符，所以 `en_us.yml` 对应 `en-US` 目录。

Key 是嵌套 YAML 路径，读取时用点号表示，例如 `shop.bought`。`Messages` facade 会绑定插件 namespace，因此 `messages.key("shop.bought")` 会产生此插件的完整 key。

## 2. MiniMessage 模板

Zero 对所有解析型模板使用 Adventure MiniMessage：

```yaml
shop:
  bought: "<green>Bought <white><item></white>."
  price: "<gold><price></gold>"
  warning: "<red><bold>Careful:</bold> <message>"
```

常用 tag 包括 `<green>`、`<gray>`、`<gold>`、`<red>`、`<bold>`、`<italic>`、`<gradient:#ffd700:#ff8c00>`、`<click:run_command:...>` 和 `<hover:show_text:...>`。完整 tag 列表请查阅 Adventure MiniMessage 文档。

两条规则可确保模板安全：

- **模板是代码。** 仅对你控制的文本使用 `Text.parsed` 或 `Arg.parsed`，例如目录文件或常量。
- **用户输入是数据。** 玩家名称、物品名称、聊天内容和文件读取内容应使用 `Arg.string`（不解析）。它会转义 MiniMessage tag，玩家名 `<red>` 不会改变消息颜色。

## 3. 选择文本工厂

| 工厂 | 是否解析 | 是否查找 key | 适用场景 |
| --- | --- | --- | --- |
| `Text.plain("Hi")` | 否 | 否 | 不可信文本和无格式常量 |
| `Text.parsed("<green>Hi")` | 是 | 否 | 可信格式文本 |
| `Text.key(messages.key("shop.title"))` | 目录模板 | 渲染时 | 无参数的目录项 |
| `Text.of(messages.key("shop.bought"), Arg...)` | 目录模板 | 渲染时并传入参数 | 携带参数的目录项 |

`Text.of(key, args...)` 会让参数随文本保留。当文本被存入物品名称或菜单标题并在之后为不同玩家渲染时尤其重要，否则参数可能过早插入。

```java
Text label = Text.of(messages.key("shop.price"),
        Arg.number("price", price));
```

## 4. 发送消息

```java
// One player, their locale.
messages.send(player, messages.key("shop.bought"),
        Arg.string("item", item.name()),
        Arg.number("price", price));

// Every recipient of the server audience, each in their own locale.
messages.send(server, messages.key("shop.announcement"));

// Render without sending; useful for item names and GUI titles.
Component rendered = messages.render(player, messages.key("shop.title"));
```

| 方法 | 行为 |
| --- | --- |
| `send(audience, text, args...)` | 展开 audience 并为每位接收者单独渲染 |
| `sendActionBar(...)` | 同上，作为 action bar 发送 |
| `sendTitle(audience, title, subtitle, args...)` | 发送标题和副标题，默认渐入 0.5 秒、停留 3 秒、渐出 1 秒 |
| `sendTitle(..., fadeIn, stay, fadeOut, ...)` | 指定时间参数 |
| `forEachRecipient(audience, text, (recipient, component) -> ...)` | 自定义投递方式 |
| `render(text, args...)` | 使用配置的回退语言渲染 |
| `render(text, locale, args...)` | 使用指定语言渲染 |
| `render(audience, text, args...)` | 按单个 audience 的语言渲染 |
| `renderOrDefault` / `sendOrDefault` | Key 缺失时使用回退文本 |
| `has(key)` / `has(path)` | 检查目录是否包含路径 |

广播时优先调用一次 `send(server, key)`，而不是循环调用 `send(player, key)`。audience 形式本来也会为每位接收者单独渲染，并且让广播逻辑更集中。

## 5. 语言选择与回退

默认 resolver 读取 `Player#locale()`，缺失时回退到 `localeFallback`，默认值为 `Locale.US`。中文客户端 `zh-CN` 的查找顺序如下：

1. `zh-cn` 目录
2. `zh` 目录
3. 回退标签，默认是 `en-us`
4. 回退语言 `en`

非玩家 audience（控制台、`Bukkit.getServer()`）使用回退语言。

如需为玩家单独保存语言，可安装 resolver：

```java
builder.localeResolver(audience ->
        audience instanceof Player player
                ? languages.getOrDefault(player.getUniqueId(), Locale.US)
                : Locale.US);
```

resolver 会在发送线程上针对每位接收者调用。标题两部分可能分别解析。请从内存映射快速读取语言，避免 resolver 阻塞。

## 6. 占位符

参数使用具名形式。目录中的名称对应 tag，不含 `<` 和 `>`：

```java
messages.send(player, messages.key("shop.bought"),
        Arg.string("item", item.name()),
        Arg.number("price", price));
```

```yaml
shop:
  bought: "<green>Bought <item> for <price>."
```

| 工厂 | 是否转义 MiniMessage | 适用场景 |
| --- | --- | --- |
| `Arg.string(name, value)` | 是 | 玩家名、物品名、自由文本 |
| `Arg.number(name, value)` | 不适用 | 数字 |
| `Arg.parsed(name, value)` | 否 | 自行构造的可信片段 |

`Text` 也可以携带自己的参数：

```java
Text.of(messages.key("shop.price"), Arg.number("price", price));
```

`Text` 参数会与传入 `send` / `render` 的参数合并。名称冲突时，调用位置提供的参数优先。

## 7. 标题、Action Bar 和物品文本

```java
messages.sendTitle(player, messages.key("shop.title"), messages.key("shop.subtitle"));
messages.sendActionBar(player, messages.key("shop.hint"));
```

物品名称和描述由 item renderer 渲染。针对特定 viewer：

```java
ItemStack icon = Items.render(spec, messages, viewer);
```

`Items.render(spec)` 只处理 `Text.plain` / `Text.parsed`。名称使用目录键时，需要传入 `Messages`；也可使用 `zero.items().render(spec, viewer)`，它会通过插件目录解析 key。

## 8. Key 缺失或模板错误

- Key 缺失时渲染为 `namespace:path`，并对每个 key 和语言记录一次警告。不会抛异常，也不会阻塞命令。
- MiniMessage 模板格式无效时，会显示原始模板并记录 `ZERO-5004`。消息不会丢失，只是不带格式。
- 消息目录缺失时记录 `ZERO-5004`，目录为空，命令仍会使用 key fallback 工作。
- `messages.has(key)` 会搜索**所有**已加载语言。只有所有语言都缺少此路径时，`sendOrDefault` 才使用 fallback 文本。公共 key 也应在 fallback 语言中定义。
- YAML 解析失败时会保留上一组目录。目录不存在或目录集合为空时，backend 不含条目。检查日志中的 `ZERO-5004`。

插件目录属于可选内容且缺失时预期可用的情况下，使用 `sendOrDefault`：

```java
messages.sendOrDefault(player, messages.key("shop.optional"),
        Text.plain("Optional message"));
```

## 9. 重载

`zero.reload()` 会一次性重载目录和所有已绑定配置，并返回 `ReloadReport`。条目数量是各语言的总数。目录警告单独写入日志，不包含在 `report.failures()` 中。重载后命令会直接使用新模板，无需重建组件。

## 10. 框架消息 Key

[兼容性政策](../advanced/compatibility.md)列出了保留的命令 key 和占位符。例如，可以在英文目录的 `shop` 节点旁添加：

```yaml
command:
  cooldown: "<red>Try again in <seconds> seconds."
  busy: "<yellow>Another /<command> <route> is still running."
```

确认对话框的按钮应通过 `Confirm.Builder.labels(...)` 翻译。内置表单 presenter 会自行提供提交和取消标签。

## 11. 常见错误

| 现象 | 原因 | 修复 |
| --- | --- | --- |
| 可信格式 `<red>` 被原样显示 | 传入了 plain 值 | 使用目录模板，或对受控模板使用 `Text.parsed` |
| 占位符没有替换 | 名称不匹配或参数缺失 | 对齐 tag 名并传入所有 `Arg` |
| 语言不正确 | 回退链中没有对应目录，或 resolver 返回错误语言 | 检查文件名和 resolver |
| Key 显示为 `ultishop:shop.buy` | Key 缺失 | 添加目录项并检查点分隔路径 |
| Key 存在却未触发回退 | 只有另一种语言定义了它 | 在 fallback 语言中添加该路径 |
| 物品名显示 `ultishop:shop.name` | renderer 没有 viewer 对应的 `Messages` | 使用 `Items.render(spec, messages, viewer)` 或 `zero.items().render(spec, viewer)` |

## 12. 验证

1. 从空目录启动，确认消息显示为 `namespace:path`，且每个 key/语言只警告一次。
2. 添加 `en.yml` 和 `zh_cn.yml`，切换客户端语言并运行同一命令。
3. 将 `"<red>"` 作为 `Arg.string` 传入，确认它按字面显示。
4. 删除一个 key，检查 fallback 结果和警告。
5. 在测试服务端重载格式错误的 YAML，确认出现 `ZERO-5004` 且旧文本仍能渲染。
6. 运行重载命令，再次发送消息，确认无需重启。

单元测试可通过 fake `TextBackend` 的 `Messages` facade 渲染并断言组件和警告行为。MiniMessage 特定断言保留一两个即可，Adventure 已有自己的 parser 测试。

## 13. 后续阅读

- [命令](./commands.md)：命令回执使用这些框架 key。
- [物品](./items.md)：本地化名称和描述。
- [消息 API 参考](../../api-reference/messages.mdx)：完整重载和工厂。
