# Zero Demo

A standalone plugin compiled against the published `com.ultikits:UltiKits-Zero` artifact. It is not
part of the library reactor; it proves the artifact is usable from an ordinary plugin project.

```bash
# From the repository root:
./mvnw -B -ntp -DskipTests -Djacoco.skip=true install
./mvnw -B -ntp -f examples/zero-demo/pom.xml package
```

Copy `target/zero-demo-0.3.0.jar` into a Paper `plugins/` directory. On first start the plugin
writes a commented `config.yml`, loads `messages/en.yml` and `messages/zh.yml`, and registers:

| Command | Shows |
| --- | --- |
| `/spawn` (`/hub`) | a cooldown-guarded teleport plus the configured greeting |
| `/home set/tp/list/delete` | typed data, tab completion from the home table and range/count queries |
| `/shop` | a paginated chest menu (left click one, right click a stack with a confirm dialog) |
| `/kit save` / `/kit give` | `Items.encode`/`decode` round-tripping through a JSON table |
| `/zero-smoke` | the console smoke check used by CI |

A join listener sends a delayed welcome through `Messages` and `Ticks.of(Duration)`, and a
`@Scheduled` heartbeat logs at `FINE`.


## Real Paper smoke test

The CI job builds this plugin and runs `scripts/paper-smoke.sh`, which starts a Paper 26.3 server,
executes `/zero-smoke` from the console and asserts the `ZERO-SMOKE OK` marker. The command exercises
commands, data persistence and item rendering; UI interactions use MockBukkit and the release UAT
checklist.
