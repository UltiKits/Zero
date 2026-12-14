---
title: "Custom platforms"
description: "Implement Platform and PlatformFactory for tests, integrators or a new server family."
---

A plugin can supply its own `Platform` to instrument adapter creation, delegate to a different
store or substitute a test double. If the customization fits an existing
[builder extension](./spi-and-adapters.md), use that extension and keep the shipped platform.

## Choose where to supply the platform

- **Managed lifecycle.** Override `ZeroPlugin.platform()` to return a custom platform. The default
  `platform()` returns `PaperPlatform.create(this)`. A plain `JavaPlugin` implements
  `PlatformFactory.create()` and keeps `Zero.builder(plugin)`.
- **Manual lifecycle.** Pass the platform to `Zero.builder(plugin, platform)` or implement the
  factory on the plugin and use `Zero.builder(plugin)`. Keep the returned instance and close it
  from `onDisable()`.
- **Paper with custom scheduling.** `PaperPlatform.create(plugin, runtimeBackend)` retains the
  Paper adapters and binds the scheduler to your runtime backend.

The host is still a Bukkit `JavaPlugin`. A custom platform alone cannot port the plugin to a
different server API. Create a new platform per instance and let Zero close it.

## Wrap the shipped platform

The repository includes a [complete forwarding implementation](https://github.com/UltiKits/Zero/blob/main/paper/src/test/java/com/ultikits/zero/testfixtures/progressive/CountingPlatform.java).
It counts calls while delegating each method to a real platform. This is useful when verifying that
optional features stay dormant. Given a plugin-local copy of that wrapper, a Paper plugin can
install it like this.

```java
public final class MyPlugin extends ZeroPlugin {
    private CountingPlatform platform;

    @Override
    protected Platform platform() {
        platform = new CountingPlatform(PaperPlatform.create(this));
        return platform;
    }

    @Override
    protected void onZeroEnabled(Zero zero) {
        zero.logger().info("Store opens during activation: " + platform.dataStore.get());
    }
}
```

`CountingPlatform` is a test fixture. Copy the pattern into your own plugin or tests. Import the
[Platform interface](https://github.com/UltiKits/Zero/blob/main/api/src/main/java/com/ultikits/zero/api/entry/Platform.java)
from `com.ultikits.zero.api.entry`. Keep forwarding `close()` to the delegate so the shipped
scheduler can cancel its tasks.

## Factory timing

| Method | First use | Important detail |
| --- | --- | --- |
| `runtime()`, `scheduler()` | Runtime construction | Use the same global-thread check and task ownership model. |
| `execution()` | Injection or the first `zero.executors()` access | Return the context-bound execution service; the runtime owns it and cancels its tasks through `Platform.close()`. |
| `config(converters)` | Declared configurations or a later on-demand bind | The factory can run more than once. |
| `commands(messages, argumentTypes, suggestions, cooldownProviders)` | Command installation | Forward every provider map. Installation needs the message facade. |
| `playerCacheCleanup(purge)` | At least one valid cache field | Return the listener for Zero to register. |
| `listenerRegistrar()` | The first `zero.listener(...)` call | Return the per-event registration port; the runtime owns the temporary listeners and removes them at close. |
| `text()`, `items(messages, marker)`, `selection()`, `execution()` | Injection or first access | Initialization may occur on the caller. A configured renderer bypasses `items`. |
| `ui(messages, itemRenderer)` | Injection or first UI access | Runs on the global thread. The backend owns its UI listener. |
| `dataStore(directory, logger, flushTimeout)` | Injection or first store access | Runs on the global thread. Forward the directory and timeout. |

Zero creates the root signal scope and the temporary-listener registry itself using the runtime's
thread check. It shuts down the UI, closes managed components, disposes signals, unregisters
remaining temporary listeners and closes an initialized store before calling `Platform.close()`.
Make close idempotent and safe when only some ports were created.

## Test the adapter

Use a plugin host such as MockBukkit for activation. The repository's
[progressive adoption tests](https://github.com/UltiKits/Zero/blob/main/bootstrap/src/test/java/com/ultikits/zero/bootstrap/ProgressiveAdoptionTest.java)
exercise these checks.

1. Enable an empty builder. Verify that optional factories such as UI and data have zero calls.
2. Access one service twice and verify that its instance is reused.
3. Exercise a global-only first access from a worker. Expect `ZERO-5001` for UI or data.
4. Fail a declaration after a store opens. Confirm another instance can acquire that directory.
5. Close twice. Confirm the delegate was closed once and its task handles were canceled.

For background, read [ADR-0014](../../development/adrs/0014-platform-spi-and-explicit-injection.md),
[ADR-0015](../../development/adrs/0015-platform-entry-interfaces.md) and
[ADR-0019](../../development/adrs/0019-progressive-adoption.md).
