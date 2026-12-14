---
title: "Troubleshoot the first run"
description: "Check the Maven dependency, plugin JAR, command registration and greeting on a clean Paper server."
---

Find the last step that worked. Maven resolving Zero, the server loading your plugin, Zero
discovering commands and a player successfully running one are four different checks.
Use a clean Paper test directory for the [HelloZero tutorial](./installation.md).

## The build cannot resolve Zero

1. In the Zero checkout, run `./mvnw --version`. The Java version should be 25. If it differs
   from `java -version`, check `JAVA_HOME` and your IDE's Maven runner.
2. Compare the version in your plugin POM with the [root POM](https://github.com/UltiKits/Zero/blob/main/pom.xml). A release note
   in a checkout does not tell you whether a repository already serves the artifact.
3. For a local build, run `./mvnw -B -ntp install` in the Zero checkout. Rebuild the plugin
   using the same local repository and Maven settings. The `package` phase alone leaves JARs
   in module output directories.
4. If Maven cannot resolve `paper-api`, check the PaperMC repository and the exact API version
   in the [example POM](./installation.md#package-zero-with-maven-shade).

## Paper cannot load the plugin

Inspect **the JAR you copied to the server**. For the shaded tutorial project, run the following
in the extracted `hello-zero/` directory.

```bash
jar tf target/hello-zero-1.0.0.jar
```

| Missing entry or symptom | Likely cause | Next check |
| --- | --- | --- |
| `plugin.yml` | A library or sources archive was copied | Deploy the plugin JAR. The Zero library has no plugin descriptor. |
| `com/example/hellozero/HelloZero.class` | The descriptor names a different class | Compare `main`, the Java package and the file name, including case. |
| `com/example/libs/hellozero/zero/Zero.class` | Shade skipped Zero or the original JAR was copied | Use compile scope for Zero, run `package` and deploy the JAR without the `original-` prefix. |
| `NoSuchMethodError` or unexpected class casts | Classes from different versions are visible together | Check the dependency tree, descriptor and shaded contents. Keep one artifact and one loading method. |
| Server refuses a Folia plugin | Missing plugin opt-in or incompatible server API | Check [region ownership](../advanced/folia-and-regions.md) before declaring support. The tutorial targets Paper. |

With [Paper libraries](./installation.md#paper-libraries) or a
[plugin loader](./installation.md#paper-plugin-loader) the Zero classes should be absent
from the plugin JAR. Look earlier in the server log for repository resolution failures.
The server uses its own repository settings and cache.

## Zero starts but the command is missing

Find the line containing `[UltiKits Zero] Scanned`. The tutorial should report one command
and one route. The class count measures scanning only. Explicit declarations can register
commands even when it says `Scanned 0 classes`.

- **No summary.** Read the first exception and every diagnostic in its cause. Verify that the
  plugin extends `ZeroPlugin` or passes a `Platform` to the builder. A custom platform can
  use the two-argument builder.
- **Zero commands.** Check for `HelloCommand.class` in the plugin JAR. Keep the top-level
  `@Command` class under the main class package with `ZeroPlugin`. With `JavaPlugin`, add
  `.command(HelloCommand.class)` or a scan before `enable()`. Disable minimization if the
  packager removes classes that are only discovered at runtime.
- **A route is present.** Try `hello Alex` in the console and `/hello Alex` in game.
  Check sender type, permissions and name collisions. A `Player` parameter restricts the
  sender unless you annotate it as a target argument. See [commands](../guides/commands.md).

## Chat displays a key or an old greeting

The active catalog is `plugins/HelloZero/messages/en.yml`. Check that the file exists on disk,
the nested key is `hello.greeting` and the placeholder is `<name>`. The example copies its
resource only if the file is absent, so rebuilding the JAR preserves operator edits.

Edit the file in the data folder and restart HelloZero. Plugins that expose their own reload
command can call `zero.reload()`. Check both the report and the logs. Catalog warnings
(`ZERO-5004`) can occur even when the report is successful. See [message lookup](../guides/messages.md)
and [reload diagnostics](../guides/errors.md).

## What to include in a report

Record the exact Java and server builds, Zero version or commit, artifact, loading method,
first relevant exception, diagnostic codes and the smallest reproduction. Remove secrets,
player data and private paths. Search the [error catalog](../../development/error-codes.md) and
[existing issues](https://github.com/UltiKits/Zero/issues) before opening a report.
