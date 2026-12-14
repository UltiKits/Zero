---
title: "Messages and locales"
description: "Write catalogs, render per recipient, escape user input and follow the locale fallback chain."
---

Give each message a dotted key and supply a MiniMessage template per locale. Inject
`com.ultikits.zero.api.text.Messages` to render the template for a player. The literal values
and named arguments in this guide use `com.ultikits.zero.kernel.text.Text` and
`com.ultikits.zero.kernel.text.Arg`.

## 1. The catalog

The built-in backend reads files in the plugin data folder. For an UltiShop plugin,
create `plugins/UltiShop/messages/en.yml` with the following content.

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

Add `plugins/UltiShop/messages/zh.yml` for Chinese clients. The missing paths fall back to English.

```yaml
shop:
  bought: "<green>已购买 <white><item></white>，花费 <gold><price></gold>。"
  title: "<gold>商店"
```

If you bundle catalogs in `src/main/resources/messages`, extract them **before** any service
loads messages. In a `ZeroPlugin`, put this helper and the hook on the main class. The existence
check preserves operator edits. A manual lifecycle can call the helper before `builder.enable()`.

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

The directory defaults to `messages`. Change it with `builder.messages("lang")`. A file name is
a locale tag: `en.yml`, `en_us.yml`, `zh_cn.yml`, `de-de.yml`. Underscores are normalised to hyphens,
so `en_us.yml` is the `en-US` catalog.

Keys are nested YAML paths written with dots: `shop.bought`. The `Messages` facade binds the
namespace, so `messages.key("shop.bought")` is the full key for this plugin.

## 2. MiniMessage is the template language

Zero uses Adventure MiniMessage for every parsed template:

```yaml
shop:
  bought: "<green>Bought <white><item></white>."
  price: "<gold><price></gold>"
  warning: "<red><bold>Careful:</bold> <message>"
```

Tags you will use most: `<green>`, `<gray>`, `<gold>`, `<red>`, `<bold>`, `<italic>`,
`<gradient:#ffd700:#ff8c00>`, `<click:run_command:...>` and `<hover:show_text:...>`. Follow the
Adventure MiniMessage documentation for the full tag list.

Two rules keep templates safe:

- **A template is code.** Only use `Text.parsed` / `Arg.parsed` for text you control, such as a
  catalog file or a constant.
- **User input is data.** Use `Arg.string` (unparsed) for player names, item names, chat input and
  anything read from a file. It escapes MiniMessage tags, so a player named `<red>` cannot recolour
  your message.

## 3. Choosing a text factory

| Factory | Parsed? | Key resolved? | Use for |
| --- | --- | --- | --- |
| `Text.plain("Hi")` | No | No | Untrusted text and constants without formatting |
| `Text.parsed("<green>Hi")` | Yes | No | Trusted formatting |
| `Text.key(messages.key("shop.title"))` | Catalog template | At render time | A catalog entry with no arguments |
| `Text.of(messages.key("shop.bought"), Arg...)` | Catalog template | At render time, with arguments | A catalog entry with arguments attached |

`Text.of(key, args...)` carries the arguments with the value. That is what you need when a text is
stored in an item name or menu title and rendered later for a different player: the
arguments travel with the text instead of being interpolated too early.

```java
Text label = Text.of(messages.key("shop.price"),
        Arg.number("price", price));
```

## 4. Sending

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

| Method | Behaviour |
| --- | --- |
| `send(audience, text, args...)` | Expands the audience into recipients and renders once per recipient |
| `sendActionBar(...)` | Same, as an action bar |
| `sendTitle(audience, title, subtitle, args...)` | Title and subtitle; default 0.5 s in, 3 s stay, 1 s out |
| `sendTitle(..., fadeIn, stay, fadeOut, ...)` | Explicit timings |
| `forEachRecipient(audience, text, (recipient, component) -> ...)` | Custom delivery |
| `render(text, args...)` | Renders for the configured fallback locale |
| `render(text, locale, args...)` | Renders for an explicit locale |
| `render(audience, text, args...)` | Renders for one audience's locale |
| `renderOrDefault` / `sendOrDefault` | Uses a fallback text when the key is missing |
| `has(key)` / `has(path)` | Whether the catalog contains the path |

Prefer one `send(server, key)` over a loop of `send(player, key)`: the audience form renders once per
recipient anyway, and it keeps the broadcast in one place.

## 5. Locale selection and fallback

The default resolver reads `Player#locale()` and falls back to `localeFallback` (default `Locale.US`).
For a player whose client is `zh-CN`, the lookup order is:

1. `zh-cn` catalog
2. `zh` catalog
3. fallback tag (`en-us` with the default)
4. fallback language (`en`)

Non-player audiences (console, `Bukkit.getServer()`) use the fallback.

To store a language per player, install a resolver:

```java
builder.localeResolver(audience ->
        audience instanceof Player player
                ? languages.getOrDefault(player.getUniqueId(), Locale.US)
                : Locale.US);
```

The resolver runs on the sending thread for each recipient. A title can resolve its two parts
separately. Keep the resolver fast by reading an in-memory map.

## 6. Placeholders

Arguments are named; the name in the catalog is the tag name without `<` and `>`:

```java
messages.send(player, messages.key("shop.bought"),
        Arg.string("item", item.name()),
        Arg.number("price", price));
```

```yaml
shop:
  bought: "<green>Bought <item> for <price>."
```

| Factory | Escapes MiniMessage | Use for |
| --- | --- | --- |
| `Arg.string(name, value)` | Yes | Player names, item names, free text |
| `Arg.number(name, value)` | — | Numbers |
| `Arg.parsed(name, value)` | No | A trusted fragment you built yourself |

A `Text` value can carry its own arguments:

```java
Text.of(messages.key("shop.price"), Arg.number("price", price));
```

`Text` merges its own arguments with arguments passed to `send`/`render`; the call-site arguments
win when a name appears twice.

## 7. Titles, action bars and item text

```java
messages.sendTitle(player, messages.key("shop.title"), messages.key("shop.subtitle"));
messages.sendActionBar(player, messages.key("shop.hint"));
```

Item names and lore are rendered by the item renderer. For a viewer-specific render:

```java
ItemStack icon = Items.render(spec, messages, viewer);
```

`Items.render(spec)` uses `Text.plain`/`Text.parsed` only; a key-backed name needs the `Messages`
overload (or the `zero.items().render(spec, viewer)` default, which resolves keys through the
plugin's catalog).

## 8. When a key is missing or a template is broken

- A missing key renders as `namespace:path` and logs one warning per key and locale. It never throws
  and never blocks a command.
- A malformed MiniMessage template renders the raw template and logs `ZERO-5004`. The message is not
  lost; it is shown unformatted.
- A missing catalog directory logs `ZERO-5004` and leaves the catalog empty. Commands keep working
  with key fallbacks.
- `messages.has(key)` searches **all** loaded locales. The fallback in `sendOrDefault` is used
  only when the path is missing everywhere. Define shared keys in your fallback language too.
- If a YAML file fails to parse, the previous set stays active. A missing directory or an empty
  set of catalogs leaves the backend with no entries. Look for `ZERO-5004` in the log.

Use `sendOrDefault` when a missing key is expected, for example a plugin that ships an optional
catalog:

```java
messages.sendOrDefault(player, messages.key("shop.optional"),
        Text.plain("Optional message"));
```

## 9. Reloading

`zero.reload()` reloads the catalog and every bound configuration in one call. It returns a
`ReloadReport`. The entry count is a count across locales. Catalog warnings are logged separately
from `report.failures()`. A command that sends a message after the reload
uses the new template without rebuilding any component.

## 10. Framework message keys

The [compatibility policy](../advanced/compatibility.md) lists the reserved command keys and
their placeholders. For example, add this block beside `shop` in the English catalog.

```yaml
command:
  cooldown: "<red>Try again in <seconds> seconds."
  busy: "<yellow>Another /<command> <route> is still running."
```

Use `Confirm.Builder.labels(...)` for translated confirmation buttons. The built-in form
presenter supplies its own submit and cancel labels.

## 11. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| Trusted formatting shows `<red>` literally | A plain value was supplied | Use a catalog or `Text.parsed` for controlled templates |
| Placeholder not replaced | Name mismatch or an argument missing | Match the tag name and pass every `Arg` |
| Wrong language | No catalog tag in the fallback chain, or the resolver returns the wrong locale | Check the file name and the resolver |
| Key shows as `ultishop:shop.buy` | Missing key | Add it to the catalog; check the dotted path |
| Key exists but fallback is skipped | Only a different language defines it | Add the path to the fallback language |
| Item name is `ultishop:shop.name` | The renderer had no `Messages` for the viewer | Use `Items.render(spec, messages, viewer)` or `zero.items().render(spec, viewer)` |

## 12. How to verify it

1. Start with an empty catalog: messages render as `namespace:path`, one warning per key/locale.
2. Add `en.yml` and `zh_cn.yml`; switch your client language and check the same command.
3. Supply `"<red>"` as an `Arg.string` value. It must be shown literally.
4. Delete a key and check the fallback path and the warning.
5. Reload malformed YAML on a test server. Check for `ZERO-5004` and verify the previous text still renders.
6. Run the reload command and send the message again without a restart.

For unit tests, render through a `Messages` facade with a fake `TextBackend`; assert the component
and the warning behaviour. Keep MiniMessage-specific assertions to one or two tests; the Adventure
library already tests its own parser.

## 13. Next

- [Commands](./commands.md) — the receipts use these framework keys.
- [Items](./items.md) — localised names and lore.
- [Messages API reference](../../api-reference/messages.mdx) — every overload and factory.
