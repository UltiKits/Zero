# Quick start

Build a Paper plugin that answers `/hello Alex` with `Hello, Alex!`. You'll package Zero with the
plugin, discover one command and load its greeting from a file you can edit after installation.
If you already have a plugin, you can keep its main class and
[register one command explicitly](../website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md).

## 1. Add the library

Start with JDK 25, Maven and a test server matching the [requirements](../website/content/docs/en/%28documentation%29/getting-started/requirements.md).
The example uses Paper, `UltiKits-Zero-Paper` and Maven Shade. Only your plugin JAR goes in
`plugins/`. Zero has no plugin descriptor and needs no `depend` entry.

### Choose one distribution

| Target | Artifact in group `com.ultikits` | Import for your main class |
| --- | --- | --- |
| Paper and Folia | `UltiKits-Zero-Paper` | `com.ultikits.zero.platform.paper.ZeroPlugin` |

`UltiKits-Zero-Paper` is the one published coordinate, and it serves both server families. It
selects the adapter when your plugin starts, so the artifact and the import stay the same for a
Folia build. A plugin targeting Folia must also meet
[Folia's threading requirements](../website/content/docs/en/%28documentation%29/advanced/folia-and-regions.md)
before declaring `folia-supported: true` in its descriptor.

### Resolve the dependency

These examples target Zero `0.9.0`. If you are working from this checkout or your repository
cannot resolve that version, run the following command **from the Zero repository root** with
JDK 25. It installs the artifact into your local Maven repository.

```bash
./mvnw -B -ntp install
```

A local install works for compiling and shading. Paper's server-side resolver has its own cache
and repository settings, independent of your developer machine's `~/.m2`.

### Generate the example from this checkout

If you have Python 3, run `python3 scripts/quickstart.py` from the Zero repository root.
The [script](../scripts/quickstart.py) collects the five files below from this page and adds the
MIT notice. Extract `target/hello-zero.zip` **outside the checkout** to keep your edits safe from
Maven's `clean` phase. Open the extracted `hello-zero/pom.xml` and continue at
[Build and verify](#build-and-verify). You can also create the same files manually.

### Package Zero with Maven Shade

In a separate `hello-zero/` directory, create this `pom.xml`. The default compile scope includes
Zero in the shaded plugin. The server provides the Paper API and Adventure at runtime.

<!-- hello-zero: pom.xml -->

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.example</groupId>
  <artifactId>hello-zero</artifactId>
  <version>1.0.0</version>

  <properties>
    <maven.compiler.release>25</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  </properties>

  <repositories>
    <repository>
      <id>papermc</id>
      <url>https://repo.papermc.io/repository/maven-public/</url>
    </repository>
  </repositories>

  <dependencies>
    <dependency>
      <groupId>com.ultikits</groupId>
      <artifactId>UltiKits-Zero-Paper</artifactId>
      <version>0.9.0</version>
    </dependency>
    <dependency>
      <groupId>io.papermc.paper</groupId>
      <artifactId>paper-api</artifactId>
      <version>26.3.build.258-stable</version>
      <scope>provided</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
        <version>3.16.0</version>
        <configuration>
          <parameters>true</parameters>
        </configuration>
      </plugin>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-shade-plugin</artifactId>
        <version>3.6.2</version>
        <executions>
          <execution>
            <phase>package</phase>
            <goals><goal>shade</goal></goals>
            <configuration>
              <createDependencyReducedPom>false</createDependencyReducedPom>
              <relocations>
                <relocation>
                  <pattern>com.ultikits.zero</pattern>
                  <shadedPattern>com.example.libs.hellozero.zero</shadedPattern>
                </relocation>
              </relocations>
            </configuration>
          </execution>
        </executions>
      </plugin>
    </plugins>
  </build>
</project>
```

Keep the relocated package outside the plugin's scan prefix. Leave JAR minimization disabled
so classes discovered by annotation survive packaging. Avoid relocating Paper, Adventure,
SnakeYAML or Gson. Include Zero's [MIT notice](../LICENSE) when distributing a bundled copy.

Create `src/main/resources/plugin.yml` with the following contents. Zero registers the command
itself, so leave out `commands`.

<!-- hello-zero: src/main/resources/plugin.yml -->

```yaml
name: HelloZero
main: com.example.hellozero.HelloZero
version: '1.0.0'
api-version: '1.21'
```

**Using Shade?** Continue to [Create the plugin](#2-create-the-plugin). The following two options
are for plugins that let Paper load Zero separately. Choose only one loading method per plugin.

### Paper libraries

Use this option when the exact coordinate is available from Paper's configured Maven mirror and
the server can reach it on the first start. Remove `maven-shade-plugin` from the POM above and add
`<scope>provided</scope>` to the Zero dependency. Append these lines at the top level of `plugin.yml`.

```yaml
libraries:
  - com.ultikits:UltiKits-Zero-Paper:0.9.0
```

Paper resolves the library before the plugin main class loads. A resolution failure there prevents
`onEnable()` from running. See the [libraries example](../examples/zero-demo-libraries/README.md)
for a minimal classpath check.

### Paper plugin loader

For a plugin already using `paper-plugin.yml`, set Zero to `provided` and omit Shade as in
the libraries example. Use the four descriptor fields from the Shade example in `src/main/resources/paper-plugin.yml`
and add a `loader` field. Keep only this descriptor and omit `libraries`.

```yaml
loader: com.example.loader.ZeroLoader
```

Add `src/main/java/com/example/loader/ZeroLoader.java`. Paper loads this class before Zero is
available. Use only the server's loader APIs here. The resolver needs both a repository and the
exact same coordinate used to compile the plugin.

```java
package com.example.loader;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;

public final class ZeroLoader implements PluginLoader {
    @Override
    public void classloader(PluginClasspathBuilder builder) {
        MavenLibraryResolver resolver = new MavenLibraryResolver();
        resolver.addRepository(new RemoteRepository.Builder(
                "central", "default", MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR).build());
        resolver.addDependency(new Dependency(
                new DefaultArtifact("com.ultikits:UltiKits-Zero-Paper:0.9.0"), null));
        builder.addLibrary(resolver);
    }
}
```

This option uses Paper's experimental loader API. Test resolution on a clean server with the
intended mirror before distributing the plugin. The [compatibility policy](../COMPATIBILITY.md)
covers class loading and relocation.

## 2. Create the plugin

Use the POM and **one** plugin descriptor from [Add the library](#1-add-the-library).
The following files complete the shaded `HelloZero` example.

```text
hello-zero/
├── pom.xml
└── src/main/
    ├── java/com/example/hellozero/
    │   ├── HelloZero.java
    │   └── HelloCommand.java
    └── resources/
        ├── plugin.yml
        └── messages/en.yml
```

### Write the greeting

Add `src/main/resources/messages/en.yml`. The file name selects English, and the nested keys
form the path `hello.greeting`. The command supplies the value of `<name>`.

<!-- hello-zero: src/main/resources/messages/en.yml -->

```yaml
hello:
  greeting: "<green>Hello, <name>!</green>"
```

### Prepare the catalog before activation

In `src/main/java/com/example/hellozero/HelloZero.java`, extend `ZeroPlugin`. The default scan
includes `com.example.hellozero` and its subpackages in this JAR.
`configure` runs before activation, so it can copy the catalog before the command requests
`Messages`. The existence check preserves the operator's edits across restarts.

<!-- hello-zero: src/main/java/com/example/hellozero/HelloZero.java -->

```java
package com.example.hellozero;

import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.platform.paper.ZeroPlugin;
import java.io.File;

public final class HelloZero extends ZeroPlugin {
    @Override
    protected void configure(ZeroBuilder builder) {
        String path = "messages/en.yml";
        if (!new File(getDataFolder(), path).exists()) {
            saveResource(path, false);
        }
    }
}
```

The platform reads catalogs from the plugin data directory. Packaging a resource in the JAR
alone leaves it invisible to the catalog loader. `configure` is optional for plugins that have
no setup work or extra declarations. Use `builder.scan("com.example.shared")` here to add another
package in the same JAR, or [declare classes explicitly](../website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md).

### Register a command by annotation

Save the following top-level class as `src/main/java/com/example/hellozero/HelloCommand.java`.
Zero supplies the constructor's `Messages` instance, infers the sender from `CommandSender` and
binds the required `<name>` argument. A name is ordinary text, so the player named in the command
doesn't have to be online.

<!-- hello-zero: src/main/java/com/example/hellozero/HelloCommand.java -->

```java
package com.example.hellozero;

import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import org.bukkit.command.CommandSender;

@Command(name = "hello", description = "Greet someone")
public final class HelloCommand {
    private final Messages messages;

    public HelloCommand(Messages messages) {
        this.messages = messages;
    }

    @Subcommand("<name>")
    public void hello(CommandSender sender, @Arg("name") String name) {
        messages.send(sender, "hello.greeting",
                com.ultikits.zero.kernel.text.Arg.string("name", name));
    }
}
```

The two `Arg` types have different jobs. The command annotation reads the argument. The text
placeholder inserts its value literally, which prevents player input from becoming MiniMessage tags.

### Build and verify

Run these commands from `hello-zero/`. If you only have the Zero checkout's Maven wrapper, replace
`mvn` with the path to its `mvnw` script.

```bash
mvn --version
mvn -B -ntp clean package
jar tf target/hello-zero-1.0.0.jar
```

1. Check Maven reports Java 25. The JAR should contain the descriptor, `messages/en.yml` and both
   plugin classes. With Shade it also contains `com/example/libs/hellozero/zero/Zero.class`.
2. Stop the test server and copy **only** `target/hello-zero-1.0.0.jar` into `plugins/`.
   Skip the `original-` JAR that Shade retains.
3. Start Paper. Find the `[UltiKits Zero] Scanned` line and check that it reports one command
   with one route. Check that `plugins/HelloZero/messages/en.yml` exists.
4. Run `hello Alex` in the console or `/hello Alex` in game. The sender should see
   **Hello, Alex!**. Run `/hello help` to see the generated usage.
5. Change the greeting in the server's copy of `en.yml` and restart. The next greeting should
   use your edit. Changing the command tree also requires a restart.

### Troubleshoot the first run

| Symptom | Check |
| --- | --- |
| Maven cannot resolve `com.ultikits` | Install this checkout locally with the same Maven settings used to build the plugin. |
| `NoClassDefFoundError` for a Zero class | With Shade, inspect the packaged JAR and remove `provided` from Zero. With Paper resolution, check the server log, mirror and version. |
| `ZeroPlugin` cannot be resolved | Use `com.ultikits.zero.platform.paper.ZeroPlugin` and keep `UltiKits-Zero-Paper` on the compile classpath. |
| No commands were found | Put `HelloCommand` in the scanned package as a top-level class. An ordinary `JavaPlugin` needs an explicit declaration or scan. |
| `ZERO-1101` at startup | Remove duplicate command definitions from the descriptor or choose a root name unused by other plugins. |
| `ZERO-1102` at startup | Make the route a public instance method returning `void`. |
| A key appears in chat or `ZERO-5004` is logged | Check the file in `plugins/HelloZero/messages/`, its YAML indentation and the exact key path. |

Read all the diagnostics inside an activation failure before restarting. See
[troubleshooting](../website/content/docs/en/%28documentation%29/getting-started/troubleshooting.md) for the next checks and the
[error catalog](error-codes/README.md) for code-specific fixes.

### Extend the plugin

`ZeroPlugin` owns activation and shutdown. Use `onZeroEnabled(Zero)` for work that needs a running
instance and `onZeroDisabled(Zero)` for cleanup. The latter receives the instance directly because
the `zero()` accessor has already been cleared. In commands and components, prefer constructor
injection. Zero initializes each service when a declaration or accessor first needs it.

| Goal | Follow-up |
| --- | --- |
| Add permissions, cooldowns or suggestions | [Commands](../website/content/docs/en/%28documentation%29/guides/commands.md) |
| Validate YAML, save changes and reload bound models | [Configuration](../website/content/docs/en/%28documentation%29/guides/configuration.md) |
| Localize greetings, titles and action bars | [Messages](../website/content/docs/en/%28documentation%29/guides/messages.md) |
| Save player records or combine writes in a transaction | [Data](../website/content/docs/en/%28documentation%29/guides/data.md) |
| Build an item, menu or form | [Items](../website/content/docs/en/%28documentation%29/guides/items.md) and [Menus and dialogs](../website/content/docs/en/%28documentation%29/guides/menus-and-dialogs.md) |
| Run delayed tasks or register listeners | [Scheduling](../website/content/docs/en/%28documentation%29/guides/scheduling.md) |
| Return asynchronous work to a player's context | [Scheduling](../website/content/docs/en/%28documentation%29/guides/scheduling.md) and [Execution contexts](../website/content/docs/en/api-reference/execution.mdx) |
| Watch state or load values asynchronously | [Signals](../website/content/docs/en/%28documentation%29/guides/signals.md) |
| Find players, entities or loaded chunks | [Selection](../website/content/docs/en/%28documentation%29/guides/selection.md) |
| Keep an existing `JavaPlugin` lifecycle | [Incremental adoption](../website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md) |
| Port an UltiTools module | [Migration guide](migration/ultitools.md) |
| Combine several features | [Cookbook](cookbook.md) |
