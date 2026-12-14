---
title: "SPI ports and adapters"
description: "Replace or wrap the command, item, UI, text and runtime backends without forking Zero."
---

An extension can change a single policy, such as the locale for a player, or replace an entire
service through its public interface. Choose the smallest extension that can implement the change.

## Builder extensions

Register these before `enable()`, or in `ZeroPlugin.configure`.

| Change | Registration |
| --- | --- |
| Item rendering | `builder.itemRenderer(renderer)` |
| Configuration scalar conversion | `builder.converter(Type.class, converter)` |
| Custom argument parsing | `builder.argument(Type.class, argumentType)` |
| Named tab-completion suggestions | `builder.suggestion("key", provider)` |
| Cooldown in seconds | `builder.cooldown("key", supplier)` |
| Scheduled period or delay in ticks | `builder.scheduleTicks("key", zero -> ticks)` |
| Per-recipient locale | `builder.localeResolver(resolver)` |

For example, a route with `@Arg(value = "category", suggest = "shop.categories")` can suggest
only the categories visible to that sender.

```java
builder.suggestion("shop.categories", (sender, prefix) ->
        List.of("food", "tools", "blocks").stream()
                .filter(name -> sender.hasPermission("shop.category." + name))
                .filter(name -> name.regionMatches(true, 0, prefix, 0, prefix.length()))
                .toList());
```

The handler must still check access for a typed category. Suggestions only affect completion.
For a custom item renderer, override both `render(spec)` and `render(spec, viewer)` if it needs
the viewer's locale. The default second overload delegates to the first.

## Platform ports

A [custom platform](./custom-platform.md) supplies the adapter for each port. These packages are
relative to `com.ultikits.zero`.

| Public contract | Package | Responsibilities |
| --- | --- | --- |
| `Platform` | `api.entry` | Create adapters on demand and close platform resources. |
| `RuntimeBackend` | `kernel.runtime.spi` | Schedule tasks, register and unregister listeners, expose the global-thread check and logger. |
| `TextBackend` | `kernel.text.spi` | Load catalogs, resolve locale fallbacks and render text. |
| `ItemRenderer` | `api.item.spi` | Render an `ItemSpec` as an `ItemStack`, including viewer-specific text. |
| `UiBackend` | `api.ui.spi` | Track menu sessions, handle dialogs and release UI registrations on shutdown. |
| `DataStore` | `kernel.data` | Own repositories, transactions and persistence. |
| `CommandInstaller` | `api.command.spi` | Validate and install commands and support uninstallation. |
| `ConfigBinder` | `api.config.spi` | Bind a model and complete its initial binding after installing validated values. |
| `ListenerRegistrar` | `api.runtime.spi` | Register one callback for one event type and remove exactly that registration. |

`Scheduler` and `SelectionService` are services supplied by the platform. The composition root
creates `SignalScope` and the temporary-listener registry behind `Zero.listener(...)`. The
[package map](../../development/repository-tree.md) lists the concrete adapters that back these
contracts.

## Integrator checklist

- Preserve each method's thread contract. Keep the first creation of server-bound state on the
  global thread and account for callbacks that may arrive after shutdown.
- Keep resources local to one plugin. Implement `uninstallAll()`, `shutdown()` or `close()` where
  the port defines one. Zero has no general close callback for an arbitrary renderer or text
  backend. Release extra resources from the owning platform.
- Use the public interface as the test boundary. Test rendering or conversion directly, then run
  an activation and shutdown test with a plugin host. Include a failed activation.
- Use published distribution artifacts in a consumer project. The internal Maven modules and
  `.internal` packages are implementation details.

For changes to Zero's own ports, see the [contribution guide](../../development/contributing.md) and
[architecture rules](../../development/architecture-rules.md). Changing a required method can break every
custom implementation.
