# Zero Demo

Use this standalone Paper plugin to try the default package scan, localized commands, JSON tables,
item rendering, menus and scheduled components. Run it on an isolated test server. Players can
obtain items and teleport without an economy or permissions setup.

## Build a local test JAR

Run from the Zero repository root with JDK 25 on your `PATH`. The [sample POM](pom.xml) compiles
against Zero with `provided` scope. The ordinary Maven JAR contains the sample classes and resources
only, and its [descriptor](src/main/resources/plugin.yml) has no `libraries` entry.

The following commands assemble one self-contained test plugin in `examples/zero-demo/target/`.
The local copy includes the library classes without relocation. For a distributed plugin,
use the [Maven Shade configuration](../../docs/quickstart.md#package-zero-with-maven-shade).

```bash
./mvnw -B -ntp install
./mvnw -B -ntp -f examples/zero-demo/pom.xml clean package
out=examples/zero-demo/target
jar --extract --file distribution/paper/target/UltiKits-Zero-Paper-0.9.0.jar \
    --dir "$out/zero" com/ultikits/zero
jar --create --file "$out/zero-demo-local.jar" \
    -C "$out/classes" . -C "$out/zero" com/ultikits/zero -C . LICENSE
jar tf "$out/zero-demo-local.jar"
```

Check for `plugin.yml`, `com/example/zerodemo/ZeroDemoPlugin.class` and `com/ultikits/zero/Zero.class`.
Place **only** `zero-demo-local.jar` in the stopped server's `plugins/` directory. The standalone
Zero library cannot serve as a server plugin.

### Install the message catalogs

Before the first start, copy [en.yml](src/main/resources/messages/en.yml) and
[zh.yml](src/main/resources/messages/zh.yml) into `plugins/ZeroDemo/messages/` on the server. The
catalog loader reads this directory. The demo bundles both files but doesn't extract them. For a
fresh test server, set `SERVER` to its root and run the following from the repository.

```bash
SERVER=/path/to/test-server
mkdir -p "$SERVER/plugins/ZeroDemo/messages"
cp -n examples/zero-demo/src/main/resources/messages/*.yml "$SERVER/plugins/ZeroDemo/messages/"
```

On startup, check for `plugins/ZeroDemo/config.yml` and the activation summary. A missing catalog
warning (`ZERO-5004`) means you should check the server's message files and restart.

## Verify the commands

Start with `zero-smoke` at the server console. Expect **ZERO-SMOKE OK selection=0** on an empty
server. The [smoke command](src/main/java/com/example/zerodemo/SmokeCommand.java) saves and reads
one row, renders a stone item and counts online players. It exercises the in-memory round trip.
For a persistence check, save a home, stop the server normally, restart and list the homes again.

| In-game command | What to verify |
| --- | --- |
| `/spawn` or `/hub` | Teleport to the world spawn, see the greeting, then repeat within three seconds to check the cooldown. |
| `/home set base`, `/home list`, `/home tp base` | Save a location, list the player's homes by name and try tab completion after `tp`. |
| `/home menu`, `/home delete base` | Select one of the first seven homes to see its name. Delete the saved location by command. |
| `/shop` or `/items` | Navigate the item pages and select an item to receive one. The icon uses a raw Paper rarity component. |
| `/kit save`, `/kit give` | Hold an item, save it, then restore a copy. A successful give displays a localized title. |

## Follow the implementation

- [ZeroDemoPlugin](src/main/java/com/example/zerodemo/ZeroDemoPlugin.java) registers the home-name
  suggestions and reads the heartbeat period and delay from [DemoConfig](src/main/java/com/example/zerodemo/DemoConfig.java).
  Edit `demo.heartbeat-ticks` or `demo.heartbeat-delay` and restart. The smoke command does not
  call `zero.reload()`.
- [JoinListener](src/main/java/com/example/zerodemo/JoinListener.java) reads the welcome delay from
  configuration and the greeting from the `demo.welcome` catalog key.
- [MarketStock](src/main/java/com/example/zerodemo/MarketStock.java) shows a signal and a scheduled
  update. The [shop](src/main/java/com/example/zerodemo/ShopCommand.java) grants items independently
  of this component.

The [Paper](../../scripts/paper-smoke.sh) and [Folia](../../scripts/folia-smoke.sh) scripts look for
`ZERO-SMOKE OK`. They currently copy the thin sample JAR and library as separate files. A skipped
CI job or a successful compile alone gives no evidence that these plugins loaded. Zero selects the
regionized backend on Folia, but the plugin still opts in to Folia and owns region-safe world
access. This sample targets Paper for the hands-on steps above.
