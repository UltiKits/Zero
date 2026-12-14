---
title: "Adopt Zero incrementally"
description: "Start on an ordinary JavaPlugin with one declaration and expand to a package scan or ZeroPlugin."
---

An existing plugin can start with a single command. Keep the current main class and choose
which objects Zero should construct. You can switch to package discovery later without changing
those declarations.

| What you need | Entry | Who closes it? |
| --- | --- | --- |
| Only values such as `Text`, `Ticks`, `Query` or `ItemSpec` | Use their factories directly | No Zero instance |
| A service on demand | `Zero.builder(this, PaperPlatform.create(this)).enable()` | Your `JavaPlugin` |
| Specific classes | `.command(...)`, `.component(...)`, `.config(...)` | Your `JavaPlugin` closes Zero, which closes its managed objects |
| An entire package | `.scan("com.example.hellozero")` | Your `JavaPlugin` |
| Automatic activation, package discovery and shutdown | `extends ZeroPlugin` | `ZeroPlugin` |

## Use values directly

You can create these values without a container or a package scan. The builder returns an
`ItemSpec`. Render it on the appropriate server thread when you need an `ItemStack`.

```java
ItemSpec icon = Items.builder(Material.DIAMOND)
        .name(Text.plain("Diamond"))
        .lore(Text.plain("Shiny"))
        .build();
Ticks delay = Ticks.of(20);
```

A standalone `SignalScope.create(...)` also works for tests or embedding, but it owns resources.
Supply a thread check and failure handler and close that scope yourself. In a plugin with a running
Zero instance, obtain its managed root through `zero.signals()`.

## Try one command in an ordinary JavaPlugin

Start with the [HelloZero files](./first-plugin.md), including the descriptor,
`messages/en.yml` and `HelloCommand.java`. Replace **only** `HelloZero.java` with this version.
For an existing plugin, merge these steps into its existing callbacks and keep its own descriptor
and class name.

```java
package com.example.hellozero;

import com.ultikits.zero.Zero;
import com.ultikits.zero.platform.paper.PaperPlatform;
import java.io.File;
import org.bukkit.plugin.java.JavaPlugin;

public final class HelloZero extends JavaPlugin {
    private Zero zero;

    @Override
    public void onEnable() {
        String path = "messages/en.yml";
        if (!new File(getDataFolder(), path).exists()) {
            saveResource(path, false);
        }
        zero = Zero.builder(this, PaperPlatform.create(this)).command(HelloCommand.class).enable();
    }

    @Override
    public void onDisable() {
        Zero current = zero;
        zero = null;
        if (current != null) {
            current.close();
        }
    }
}
```

Rebuild and restart. The activation summary should read `Scanned 0 classes` and show one command.
Run `/hello Alex`. The reply is the same as in the first plugin. Remove any old registration of
`hello` from the plugin descriptor and manual command map before trying the new handler.

If you only want a service, omit `.command(HelloCommand.class)`. The empty builder is valid.
For example, `zero.messages()` loads the catalog without opening the JSON store.

The two-argument builder takes the platform explicitly; `PaperPlatform.create(this)` selects the
Paper or Folia runtime backend. An ordinary `JavaPlugin` can instead implement `PlatformFactory`
and return `PaperPlatform.create(this)` from `create()`, which keeps the one-argument
`Zero.builder(this)` call. `PlatformFactory` is now only the custom-platform seam.

## Expand the declarations

The [Zero Plain example](../cookbook/plain-plugin-sample.md) uses a configuration model and
a command together. The order of the calls does not determine the initialization order.

```java
zero = Zero.builder(this, PaperPlatform.create(this))
        .command(GreetCommand.class)
        .config(PlainConfig.class)
        .enable();
```

- `.config(...)` declares a `@ConfigFile` class extending `ConfigModel`. Activation binds it before
  instantiating the components and commands that depend on it.
- `.component(...)` declares a `@Component` or `@Service`. Zero handles injection, lifecycle hooks,
  listener registration, `@Scheduled` methods and `@PlayerCache` cleanup.
- `.command(...)` declares a `@Command`. Zero constructs it and installs its routes.

A missing annotation fails at the builder call with `IllegalArgumentException`. Invalid shapes such
as a nested class or a duplicate route fail during activation. Read the diagnostic list and fix the
declarations before restarting. A builder can be enabled once.

## Scan a package and keep your lifecycle

In the ordinary `HelloZero` main class above, replace only the builder line.

```java
zero = Zero.builder(this, PaperPlatform.create(this)).scan("com.example.hellozero").enable();
```

The scan reads matching top-level classes in the plugin JAR, including subpackages. Separate
dependency JARs and the server classpath are outside this scan. Keep explicit declarations for
classes outside the chosen prefix. Classes declared both ways are installed once.

Rebuild and check `/hello Alex` again. The scanned class count changes, but the command still runs
once. Keep `onDisable()` while you own the lifecycle.

## Let ZeroPlugin manage the lifecycle

Use the [original HelloZero main class](./first-plugin.md#prepare-the-catalog-before-activation)
when you want Zero to manage activation and shutdown. `ZeroPlugin` lives in
`com.ultikits.zero.platform.paper`; import it from there. The superclass registers the main
package from the plugin descriptor as its default scan prefix. Additional prefixes and
declarations in `configure(ZeroBuilder)` are merged with it.

| Existing code | Where it goes |
| --- | --- |
| Extract catalogs before building, add converters or providers | `configure(ZeroBuilder)` |
| Work that uses the running instance | `onZeroEnabled(Zero)` |
| Plugin-specific cleanup while services are still available | `onZeroDisabled(Zero)`, using its parameter |
| Manual `enable()`, field assignment and `close()` | Remove these when switching to `ZeroPlugin`. The superclass owns both final lifecycle methods. |

## Initialize services on the right thread

A service can be created by an accessor or by injection. Related services may be initialized
together. For example, the default UI also requests the item renderer and message catalog.

| Operation | Thread requirement |
| --- | --- |
| Enable, reload, close, first UI access, first data store access including `zero.data(...)` | Server global thread. An off-thread first UI or store access raises `ZERO-5001`. |
| Bind an undiscovered model with `zero.config(Type.class)` | Server global thread. The model then joins `zero.reload()`. Declare constructor dependencies before activation. |
| Obtain `messages()`, `items()`, `selection()` or `signals()` | The calling thread may initialize the service. Each method on the returned object still has its own requirements. |
| Evaluate a live selection or write a signal | Server global thread, even after initialization. |

Avoid creating new closeable services during teardown. Once shutdown begins, late initialization
can fail with `ZERO-5002`. See [Lifecycle and rollback](../core-concepts/lifecycle.md),
[Runtime and threading](../core-concepts/runtime-and-threading.md) and
[Compatibility](../advanced/compatibility.md).
