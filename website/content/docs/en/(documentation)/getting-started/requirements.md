---
title: "Requirements"
description: "The JDK, server, API version and access-mode decisions you make before adding the library."
---

Use JDK 25 to compile the plugin and Java 25 to run the test server. Check the JVM selected by
Maven separately from the one in your shell or IDE.

```bash
java -version
javac -version
mvn --version
```

The Zero checkout includes a wrapper. Run `./mvnw --version` from the repository root, or
`mvnw.cmd --version` on Windows. If Maven reports another JDK, set `JAVA_HOME` to the JDK 25
directory and put its `bin` first on `PATH`. Check your IDE's Maven runner and the server launch
script if either still uses a different version.

## Server and build requirements

| Check | What the examples use |
| --- | --- |
| Server API | Paper `26.3.build.258-stable`, or a Folia build exposing the same Paper API |
| Plugin descriptor | `api-version: '1.21'` as declared in the samples. This value alone does not imply support for other server versions. |
| Dependencies | The server provides Paper and Adventure. Use `provided` for `paper-api` in Maven. |
| Build tools | The repository pins Maven 3.9.11 through its wrapper. A consumer project can use its own Maven installation. |
| Network | First-time builds fetch dependencies, including the Paper API from PaperMC's repository. Server downloads depend on your loading method. |

The [compatibility policy](../advanced/compatibility.md) defines the exact support boundary.
Spigot and Bukkit-only servers are outside that boundary. Zero's public API is experimental
during `0.x`. Review the [release notes](../../development/releases/index.md) when changing versions.

## Choose how to deploy

1. **Artifact.** Use `UltiKits-Zero-Paper` for Paper and Folia; the runtime backend is selected
   at startup. The [installation guide](./installation.md#choose-one-distribution) pairs the
   artifact with its Java entry point.
2. **Loading.** Choose Shade for a self-contained plugin or a locally built Zero version.
   Paper's `libraries` or a custom `PluginLoader` requires a separately resolvable version when
   using a remote repository. Keep the build and server versions identical.
3. **Folia.** Review [Folia and regions](../advanced/folia-and-regions.md) before enabling
   `folia-supported`. The global scheduler cannot guarantee safe access to arbitrary entities or
   chunks. The hands-on examples use Paper.

## Building from source

When using this checkout as the dependency source, run `./mvnw -B -ntp install` from the
repository root. Maven runs verification and installs the built artifacts into the local
repository used by your plugin build. Running only `verify` leaves them in module output
directories. See [Build and gates](../../development/build-and-gates.md) if you are changing Zero itself.

Continue to [Install the library](./installation.md).
