---
title: "Guides"
description: "Find a guide by task, follow its examples and check the result."
---

Choose a task below. For setup, start with [installation](../getting-started/installation.md)
and [your first plugin](../getting-started/first-plugin.md). If the plugin already extends
`JavaPlugin`, follow [progressive adoption](../getting-started/progressive-adoption.md).

## Build a shop feature

Each guide uses examples from a fictional plugin called UltiShop. The snippets illustrate
individual features. Supply your own services for business rules such as pricing and delivery.
For a working project with imports, a build and plugin resources, see the
[demo plugin](../cookbook/sample-plugin.md).

| Task | Guide | API |
| --- | --- | --- |
| Add `/shop` routes, permissions, completions and rate limits | [Commands](./commands.md) | [Annotations and parsers](../../api-reference/commands.mdx) |
| Validate YAML and apply operator edits | [Configuration](./configuration.md) | [ConfigModel](../../api-reference/configuration.mdx) |
| Translate receipts, titles and item labels | [Messages](./messages.md) | [Messages and Text](../../api-reference/messages.mdx) |
| Save orders and debit a wallet together | [Data](./data.md) | [Repository and Query](../../api-reference/data.mdx) |
| Render icons and persist item stacks | [Items](./items.md) | [ItemSpec and Items](../../api-reference/items.mdx) |
| Present a menu, page through entries and collect input | [Menus and dialogs](./menus-and-dialogs.md) | [UiService](../../api-reference/ui.mdx) |
| Run a restock timer and remove player state on quit | [Scheduling and listeners](./scheduling.md) | [Runtime](../../api-reference/runtime.mdx) |
| Wait for a player's next click | [Scheduling and listeners](./scheduling.md#temporary-listeners) | [ZeroListener](../../api-reference/runtime.mdx#temporary-listeners) |
| Refresh an open menu when stock changes | [Signals](./signals.md) | [SignalScope](../../api-reference/signals.mdx) |
| Broadcast within a radius or look up a player | [Selection](./selection.md) | [SelectionService](../../api-reference/selection.mdx) |

## Wire the examples into a plugin

- With `ZeroPlugin`, put declarations in the package of the main class from `plugin.yml` or a
  subpackage. Use `configure(ZeroBuilder)` for extra packages, converters and providers.
- With a manual lifecycle, pass the example classes to `builder.command(...)`,
  `builder.component(...)` or `builder.config(...)` before `enable()`. A bare builder scans nothing.
  Close the returned instance in `onDisable()`.
- Inject services through constructors. See [dependency injection](../core-concepts/dependency-injection.md)
  for available types. The command annotation `kernel.command.annotation.Arg` and the message
  placeholder `kernel.text.Arg` share a name. Qualify one when using both in a class.
- Examples involving players, inventories and worlds assume Paper. Read
  [Folia and regions](../advanced/folia-and-regions.md) before using them on a regionized server.

## Troubleshooting and migration

For an activation error or an unexpected reload result, start with
[error handling](./errors.md) and look up the [diagnostic code](../../development/error-codes.md).
For an existing UltiTools module, follow the [migration table](./migration-from-ultitools.md).
