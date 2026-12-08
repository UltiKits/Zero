# Zero Demo

A standalone plugin compiled against the published `com.ultikits:UltiKits-Zero` artifact. It is not
part of the library reactor; it proves the artifact is usable from an ordinary plugin project.

```bash
# From the repository root:
./mvnw -B -ntp -DskipTests -Djacoco.skip=true install
./mvnw -B -ntp -f examples/zero-demo/pom.xml package
```

Copy `target/zero-demo-0.1.0.jar` into a Paper `plugins/` directory. On first start the plugin
writes `config.yml` with a commented `spawn.greeting`, loads `messages/en.yml`, and registers
`/spawn` (alias `/hub`). Running it teleports the player to the world spawn and sends both the
catalog message and the configured greeting.
