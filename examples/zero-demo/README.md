# Zero Demo

A standalone plugin compiled against the published `com.ultikits:UltiKits-Zero` artifact. It is not
part of the library reactor; it proves the artifact is usable from an ordinary plugin project.

```bash
# From the repository root:
./mvnw -B -ntp -DskipTests -Djacoco.skip=true install
./mvnw -B -ntp -f examples/zero-demo/pom.xml package
```

Copy `target/zero-demo-0.5.0.jar` into a Paper or Folia `plugins/` directory. The demo uses the
universal artifact, so `UniversalPlatform.create(this)` selects the matching platform at runtime. On first start the plugin
writes a commented `config.yml`, loads `messages/en.yml` and `messages/zh.yml`, and registers:

| Command | Shows |
| --- | --- |
| `/spawn` (`/hub`) | a cooldown-guarded teleport plus the configured greeting |
| `/home set/tp/list/delete` | typed data, tab completion from the home table and range/count queries |
| `/home menu` | a chest menu built by row/column with a filled border |
| `/shop` | a paginated chest menu (left click one, right click a stack with a confirm dialog); the icons use a raw `RARITY` component outside the snapshot |
| `/kit save` / `/kit give` | `Items.encode`/`decode` round-tripping through a JSON table, with a localized title after a successful give |
| `/zero-smoke` | the console smoke check used by CI |

A join listener sends a delayed welcome through `Messages` and `Ticks.of(Duration)`, and a
`@Scheduled(periodKey = "demo.heartbeat")` heartbeat logs at `FINE`. Its period and delay come from
`demo.heartbeat-ticks`/`demo.heartbeat-delay` through `ZeroBuilder.scheduleTicks`, so editing the
configuration and running `/zero-smoke` after `zero.reload()` (or restarting) applies the new timing.
`DemoConfig.onReload()` invalidates the cached shop title so the next `/shop` reads the new value.


## Real-server smoke tests

The CI jobs build this plugin and run `scripts/paper-smoke.sh` (Paper 26.3) or
`scripts/folia-smoke.sh` (Folia, when `FOLIA_DOWNLOAD_URL` is configured). Both start the server,
execute `/zero-smoke` from the console and assert the `ZERO-SMOKE OK` marker. The command exercises
commands, data persistence and item rendering; UI interactions use MockBukkit and the release UAT
checklist.
