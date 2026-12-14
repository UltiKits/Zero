---
title: "Lifecycle and rollback"
description: "How discover, validate and activate turn declarations into a running plugin without partial state."
---

Choose who will close the instance before adding declarations. A `ZeroPlugin` handles startup and
shutdown itself. With a plain `JavaPlugin`, keep the instance returned by `enable()` in a field
and close it from `onDisable()`. Both paths use the same runtime.

## Startup order

```text
create platform → configure builder → enable()
    discover and check declarations
    prepare container and services
    bind declared configurations
    construct components and register player-cache cleanup
    create and install commands
    register listeners and scheduled tasks
    mark running
ZeroPlugin only → onZeroEnabled(zero)
```

1. **Choose the platform.** `ZeroPlugin.platform()` defaults to `PaperPlatform.create(plugin)`,
   which selects the Paper or Folia runtime backend. A plain `JavaPlugin` passes a platform to
   `Zero.builder(plugin, platform)`; the one-argument builder resolves a `PlatformFactory` the
   plugin implements.
2. **Declare classes.** `ZeroPlugin` adds the package of the main class from the plugin descriptor
   before calling `configure(builder)`. The plain builder starts with no scan. Explicit declarations
   and scanned names are merged by class name. The builder is single-use, even if startup fails.
3. **Discover.** Zero checks class shape without running class initializers. A log entry showing
   `Scanned 0 classes` can be correct for explicit declarations. Check the separate component,
   configuration, command and route counts.
4. **Bind and construct.** Zero registers the host, scheduler and service providers. It creates
   declared models, binds their files and calls `onBound()`. A configuration's own `@PostConstruct`
   runs **before** binding. Use `onBound()` for work that requires file values. Components that
   inject the model receive the bound object.
5. **Install.** After component creation, Zero inspects player caches, builds command instances,
   validates routes, installs commands and registers listeners and schedules. A command needs the
   message catalog even if its constructor only asks for a logger.

The first injection or accessor that needs a service may initialize it at startup or later.
For example, `zero.config(ExtraConfig.class)` can bind an undeclared model during play. It then
joins future reloads. Declare it up front if a startup constructor needs it. A failed on-demand
bind never joins the reload set. The container still owns a model it already constructed and
can call its `@PreDestroy` during shutdown.

## Rollback

Builder argument errors can surface immediately. Discovery, binding and command compilation can
each aggregate errors from that step. A failed constructor may stop activation before the next
step is checked. Inspect [all diagnostics](./errors-and-api-stability.md), fix them and restart.

A failure inside runtime activation runs the close path for resources already acquired. In a
`ZeroPlugin`, a throwing `onZeroEnabled` also closes the newly created instance. Rollback removes
registered resources and releases an opened data directory lock. Files already written and
side effects in your constructors or callbacks can survive. Pair external registrations with
cleanup and make that cleanup tolerate partial initialization.

## Close

`ZeroPlugin.onEnable` and `onDisable` are final. Use the supplied instance in both hooks. During
`onZeroDisabled`, the plugin has already cleared the field used by `zero()`.

```java
@Override
protected void onZeroEnabled(Zero zero) {
    zero.logger().info("Shop is ready");
}

@Override
protected void onZeroDisabled(Zero zero) {
    zero.logger().info("Closing the shop");
}
```

The disable hook runs **before** close. The base class still calls close if the hook throws.
A [plain JavaPlugin](../cookbook/plain-plugin-sample.md) implements shutdown directly.

```java
@Override
public void onDisable() {
    if (zero != null) {
        zero.close();
        zero = null;
    }
}
```

Call `Zero.close()` on the global thread. It is idempotent. The order matters for cleanup.

| Step | Effect |
| --- | --- |
| Registration ledger | Cancel annotated schedules, unregister listeners, uninstall commands, remove player-cache cleanup and shut down UI sessions in reverse registration order. |
| Container | Invoke `@PreDestroy` in reverse creation order. The UI is already shut down. Existing signals and store are still available. |
| Signals | Dispose child scopes and the root graph. |
| Data | Write open tables synchronously and release the directory lock. |
| Platform | Close the scheduler and cancel remaining tasks created through its facade. |

During shutdown, avoid starting new work. First-time creation of a store, UI, signal scope or
configuration is rejected. After close, service access through `Zero` fails with `ZERO-5002`.

## Reload

```java
ReloadReport report = zero.reload();
report.failures().forEach(diagnostic -> zero.logger().warning(diagnostic.format()));
```

Run this on the global thread. Zero reloads the catalog, tries each bound configuration and
restarts schedules whose timing comes from a provider. Each model is independent. Invalid input
leaves its previous values intact. If `onReload()` throws, the new values are already installed.
A provider that fails to resolve leaves its previous schedule running. Check the server log for
catalog warnings even if the report succeeds.

Reload keeps components, command routes and open tables in place. Restart the server to pick up a
new plugin build. See the [compatibility policy](../advanced/compatibility.md) for the full contract.
