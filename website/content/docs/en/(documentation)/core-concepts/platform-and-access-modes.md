---
title: "Platform model and access modes"
description: "One artifact, one Platform SPI, one plugin base class and exactly one way onto the classpath."
---

Use the one published artifact. Then decide how the server will load it. The plugin's lifecycle is
independent of that choice.

## Choose an entry

| Target | Maven artifact under `com.ultikits` | Main class |
| --- | --- | --- |
| Paper and Folia, one plugin JAR | `UltiKits-Zero-Paper` | `com.ultikits.zero.platform.paper.ZeroPlugin` |

`UltiKits-Zero-Paper` probes `io.papermc.paper.threadedregions.RegionizedServer` to select its
runtime backend. For a Folia target also review [region ownership](../advanced/folia-and-regions.md)
before declaring support in the plugin descriptor.

`ZeroPlugin` declares the platform itself: `platform()` defaults to
`PaperPlatform.create(this)`. The main class adopts the full lifecycle with a single declaration.

```java
public final class MyPlugin extends ZeroPlugin {}
```

A plain `JavaPlugin` calls `Zero.builder(this, PaperPlatform.create(this))` and owns its
[activation and cleanup](./lifecycle.md), or implements `PlatformFactory` and keeps the
one-argument `Zero.builder(this)`. Both paths resolve a `Platform` for one plugin instance.
A custom implementation can pass any `Platform` to `Zero.builder(this, platform)` or override
`ZeroPlugin.platform()`. The [custom platform guide](../advanced/custom-platform.md) explains
the factory calls and cleanup contract.

## Choose one deployment mode

| Situation | Build | Runtime |
| --- | --- | --- |
| Offline or self-contained deployment | Compile against Zero, shade and relocate it | Load the private copy in your plugin JAR |
| Paper resolves libraries for a Bukkit descriptor | Compile with `provided` | Add the same coordinate and version to `plugin.yml` under `libraries` |
| A Paper plugin already uses a loader | Compile with `provided` | Register a `PluginLoader` in `paper-plugin.yml` to resolve the artifact |

Check the [quickstart](../getting-started/installation.md) for complete build and loader examples. With
`libraries`, add this coordinate to the descriptor.

```yaml
libraries:
  - com.ultikits:UltiKits-Zero-Paper:0.9.0
```

A runtime resolver needs access to the exact published artifact on a cold cache. A local Maven
install on your development machine does not populate the server's cache. A failed resolution can
prevent `onEnable` from running at all.

## Keep Zero private to the plugin

Relocate only the library's package into a unique namespace if you shade. Keep Paper, Adventure
and other server types on the server classpath.

```xml
<relocation>
  <pattern>com.ultikits.zero</pattern>
  <shadedPattern>com.example.myplugin.libs.zero</shadedPattern>
</relocation>
```

Use `jar tf path/to/plugin.jar` to verify deployment. In the shaded example, look for
`com/example/myplugin/libs/zero/Zero.class` and check that the original package is absent.
For loader-based deployments, neither copy belongs in your plugin JAR. Keep cross-plugin APIs free
of Zero objects. Distinct class loaders may load incompatible copies of the same class name.

See the [compatibility policy](../advanced/compatibility.md) for the full support boundary and
[adapter inventory](../../development/repository-tree.md) for platform-specific details.
