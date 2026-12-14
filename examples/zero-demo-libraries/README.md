# Zero Demo with Paper libraries

This sample checks that Paper can resolve Zero before loading
[LibrariesDemoPlugin](src/main/java/com/example/zerolibraries/LibrariesDemoPlugin.java).
It has no commands, listeners or configuration. For an interactive example, see
[Zero Plain](../zero-plain/README.md).

## Check the two dependency declarations

- [pom.xml](pom.xml) declares `com.ultikits:UltiKits-Zero-Paper:0.9.0` as `provided`. Maven needs this
  dependency for compilation and leaves the classes out of the plugin.
- [plugin.yml](src/main/resources/plugin.yml) lists the same coordinate under `libraries`. Paper
  uses its own configured Maven mirror and server cache to provide the classes at startup.

A local Maven install on the build machine only satisfies the first step. The exact version must
also be available through Paper's resolver. If it is unpublished or you need an offline first
start, use the [Shade example](../../docs/quickstart.md#package-zero-with-maven-shade).

## Build and verify

Run from the repository root with JDK 25. The first command installs the checkout locally. Skip it
when testing an artifact already available to Maven.

```bash
./mvnw -B -ntp install
./mvnw -B -ntp -f examples/zero-demo-libraries/pom.xml clean package
jar tf examples/zero-demo-libraries/target/zero-demo-libraries-0.9.0.jar
```

1. Check that the JAR contains `plugin.yml` and `LibrariesDemoPlugin.class`. It should have no
   `com/ultikits/zero/` entries.
2. Copy only `zero-demo-libraries-0.9.0.jar` into a stopped Paper test server's `plugins/`
   directory, then start it with network access to the configured repository.
3. Look for `ZeroDemoLibraries` enabling and the `[UltiKits Zero] Scanned` summary with zero
   commands. A cached copy under the server's `libraries/` directory may prevent a fresh download.

If startup fails before that summary, compare the two versions, inspect the server's resolution
log and confirm the mirror has the POM and JAR. Keep this mode separate from shading and from a
custom [Paper plugin loader](../../docs/quickstart.md#paper-plugin-loader).
