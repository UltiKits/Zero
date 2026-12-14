# Zero Plain

Keep your own `JavaPlugin` lifecycle while letting Zero construct one command and bind one
configuration model. This sample uses explicit declarations and performs no package scan.

## Run on a Paper test server

From the repository root, use JDK 25 for both Maven and `jar`. The [sample POM](pom.xml) uses
`provided` scope, and [plugin.yml](src/main/resources/plugin.yml) has no `libraries` entry.
The following commands put the sample and Zero classes in one JAR for a local test.

```bash
./mvnw -B -ntp install
./mvnw -B -ntp -f examples/zero-plain/pom.xml clean package
out=examples/zero-plain/target
jar --extract --file distribution/paper/target/UltiKits-Zero-Paper-0.9.0.jar \
    --dir "$out/zero" com/ultikits/zero
jar --create --file "$out/zero-plain-local.jar" \
    -C "$out/classes" . -C "$out/zero" com/ultikits/zero -C . LICENSE
jar tf "$out/zero-plain-local.jar"
```

Verify that the JAR contains `plugin.yml`, `messages/en.yml`, `com/example/zeroplain/PlainPlugin.class`
and `com/ultikits/zero/Zero.class`. This test bundle keeps Zero's original package. For distribution,
use [Maven Shade with relocation](../../docs/quickstart.md#package-zero-with-maven-shade).

1. Stop the test server. Install only `examples/zero-plain/target/zero-plain-local.jar` in `plugins/`.
2. Start Paper. The log should show zero classes scanned, one configuration and one command.
   Check for `plugins/ZeroPlain/plain.yml` and `plugins/ZeroPlain/messages/en.yml`.
3. Run `greet Alex` at the console or `/greet Alex` in game. Expect **Hello Alex.** followed by an
   explanation of the plugin's lifecycle.
4. Set `greet.announce` to `false` in the server's `plain.yml` and restart. Repeat the command and
   check that only the greeting appears.

## Follow the code

[PlainPlugin](src/main/java/com/example/zeroplain/PlainPlugin.java) copies the
[English catalog](src/main/resources/messages/en.yml) before enabling Zero. The configuration is
bound during activation, so the constructor of [GreetCommand](src/main/java/com/example/zeroplain/GreetCommand.java)
can request both `Messages` and [PlainConfig](src/main/java/com/example/zeroplain/PlainConfig.java).

```java
zero = Zero.builder(this, PaperPlatform.create(this))
        .command(GreetCommand.class)
        .config(PlainConfig.class)
        .enable();
```

The plugin closes the instance in `onDisable()`. To try discovery, replace the two declarations
with `.scan("com.example.zeroplain")` and repeat the checks. If you switch to `ZeroPlugin`, move
catalog extraction into `configure(ZeroBuilder)` and remove both manual lifecycle methods.
See [Incremental adoption](../../website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md) for the
trade-offs.
