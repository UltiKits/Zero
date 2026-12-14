# UltiKits Zero

[![CI](https://github.com/UltiKits/Zero/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/UltiKits/Zero/actions/workflows/ci.yml)
[![Java 25](https://img.shields.io/badge/Java-25-orange)](COMPATIBILITY.md)
[![Paper 26.3](https://img.shields.io/badge/Paper-26.3-blue)](COMPATIBILITY.md)
[![Folia](https://img.shields.io/badge/Folia-supported-blueviolet)](COMPATIBILITY.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

[简体中文](README.zh-CN.md) · [Documentation](https://ultikits.github.io/Zero/) · [Quick start](docs/quickstart.md) · [API reference](website/content/docs/en/api-reference/index.mdx) · [Changelog](CHANGELOG.md)

UltiKits Zero is a Java library for **Paper and Folia plugin authors**. Start with a single
typed command in a `JavaPlugin`. Add configuration, localized messages, menus or persistent data as
you need them. Each plugin owns its own instance. Zero requires no companion plugin, global registry
or additional third-party runtime libraries beyond what the server provides.

Paper and Folia differences stay explicit. `zero.executors()` provides global, asynchronous, region
and entity contexts, and an `Execution` chain returns an asynchronous result to the owning player or
entity context without pretending that every region shares one thread.

This checkout targets **0.9.0** and **JDK 25**. The API is experimental before 1.0.
Check [compatibility](COMPATIBILITY.md) for the exact Paper build and
[Folia thread ownership](website/content/docs/en/%28documentation%29/advanced/folia-and-regions.md) before choosing a server.

## Run a first command on Paper

The [quick start](docs/quickstart.md) builds a plugin that answers `/hello Alex` with
**Hello, Alex!** It includes the Maven project, both Java files, a message catalog and a
`plugin.yml` with `api-version: '1.21'`. The plugin shades Zero into its own JAR.

To build the same project straight from the tutorial, run these commands in a fresh checkout
with JDK 25, Python 3 and unzip. The wrapper supplies Maven.

```bash
./mvnw -B -ntp install
python3 scripts/quickstart.py
unzip target/hello-zero.zip -d target
./mvnw -B -ntp -f target/hello-zero/pom.xml package
```

Copy **only** `target/hello-zero/target/hello-zero-1.0.0.jar` to the stopped test server's
`plugins/` directory. Start Paper and enter `hello Alex` in the console. To customize the
greeting, edit `plugins/HelloZero/messages/en.yml` and restart. Extract the ZIP outside
`target/` before working on your own plugin, since a root `clean` removes that directory.

## Add Zero to an existing plugin

Pick one distribution from the Maven group `com.ultikits` and one way to load it.

| Server target | Artifact | Main class |
| --- | --- | --- |
| Paper and Folia, backend selected at startup | `UltiKits-Zero-Paper` | `extends ZeroPlugin` |

- [Shade and relocate](docs/quickstart.md#package-zero-with-maven-shade) for a self-contained
  plugin. A local `./mvnw install` makes the checkout available to your plugin build.
- [Paper libraries](docs/quickstart.md#paper-libraries) and a
  [Paper plugin loader](docs/quickstart.md#paper-plugin-loader) use `provided` scope.
  Confirm the server's repository can resolve the selected version before deployment.
  Zero itself never downloads dependencies.

The tutorial uses `ZeroPlugin` to manage startup, scan the main package and close the instance.
If you already extend `JavaPlugin`, replace just the tutorial's main class with this one.
Keep its [HelloCommand and resources](docs/quickstart.md#2-create-the-plugin).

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
        if (!new File(getDataFolder(), "messages/en.yml").exists()) {
            saveResource("messages/en.yml", false);
        }
        zero = Zero.builder(this, PaperPlatform.create(this))
                .command(HelloCommand.class)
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

The manual builder scans only when you call `scan(...)`. Declare individual classes with
`command`, `component` and `config` or combine them with a scan. The same class is installed once.
[Incremental adoption](website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md) covers first use,
thread requirements and the two-argument builder for custom platforms.

## Find a working example

| Task | Guide | Code or reference |
| --- | --- | --- |
| Parse commands and inject a YAML model | [Commands](website/content/docs/en/%28documentation%29/guides/commands.md) · [Configuration](website/content/docs/en/%28documentation%29/guides/configuration.md) | [Plain JavaPlugin](examples/zero-plain/README.md) |
| Translate messages and display items | [Messages](website/content/docs/en/%28documentation%29/guides/messages.md) · [Items](website/content/docs/en/%28documentation%29/guides/items.md) | [Demo plugin](examples/zero-demo/README.md) |
| Save and query JSON rows | [Data](website/content/docs/en/%28documentation%29/guides/data.md) | [Repository and transactions](website/content/docs/en/api-reference/data.mdx) |
| Refresh a menu as stock changes | [Menus and dialogs](website/content/docs/en/%28documentation%29/guides/menus-and-dialogs.md) · [Signals](website/content/docs/en/%28documentation%29/guides/signals.md) | [Cookbook](docs/cookbook.md) |
| Schedule work or select online players | [Scheduling](website/content/docs/en/%28documentation%29/guides/scheduling.md) · [Selection](website/content/docs/en/%28documentation%29/guides/selection.md) | [Threading](website/content/docs/en/%28documentation%29/core-concepts/runtime-and-threading.md) |
| Wait for a player's next click or block selection | [Scheduling and listeners](website/content/docs/en/%28documentation%29/guides/scheduling.md) | [Cookbook](docs/cookbook.md) |
| Diagnose a failure | [First-run checks](website/content/docs/en/%28documentation%29/getting-started/troubleshooting.md) · [Error handling](website/content/docs/en/%28documentation%29/guides/errors.md) | [Error codes](docs/error-codes/README.md) |
| Upgrade a plugin | [UltiTools migration](docs/migration/ultitools.md) · [Zero upgrades](docs/deprecation.md) | [0.9.0 notes](docs/releases/0.9.0.md) |

## Work on Zero

Run `./mvnw -B -ntp clean verify` with JDK 25. The library JAR is built under
`distribution/paper/target/`. The `qa` module also writes a `structure-report.md`. The [repository map](docs/architecture/current-tree.md) explains the
module boundaries and how they map to the public API.

[Documentation map](docs/README.md) · [Build and checks](PROJECT.md) · [Contributing](CONTRIBUTING.md) · [Docs site](website/README.md) · [MIT license](LICENSE)
