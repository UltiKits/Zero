# Migrating an UltiTools module to UltiKits Zero

Port an UltiTools module one feature at a time. This guide targets the Zero API in this checkout
and supersedes appendix B of the original design. If your plugin already uses Zero, follow
the [upgrade ledger](../deprecation.md).

## Plan the migration

1. Inventory the module's commands, listeners, config paths, locale files, stored IDs, services and
   integrations with the host. Keep a working copy of the original plugin, config and data.
2. Start with a [standalone Paper plugin](../quickstart.md) or an
   [existing JavaPlugin](../../website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md). Keep the build
   dependency and runtime distribution aligned. Remove a host dependency only after porting
   all calls that require it.
3. Move one command, its configuration and a service. Choose one owner for the command root
   and its listeners to avoid double registration. Test on an isolated server with copied data.
4. Check behavior as both console and player. Verify permission denial, failed reloads, a
   normal stop and restart, and the stored values after restart before switching live traffic.

## Before and after

| UltiTools | Zero `0.9.0` |
| --- | --- |
| `UltiToolsPlugin` / `@UltiToolsModule` | Extend `ZeroPlugin` for automatic scanning and shutdown, or on a plain `JavaPlugin` call `Zero.builder(this, PaperPlatform.create(this))` (or implement `PlatformFactory` and keep `Zero.builder(this)`). |
| `UltiToolsAPI.connect(this)` | no connection; one `Zero` instance per plugin |
| `@Service` / `@Component` / `@Autowired` | same names, `com.ultikits.zero.kernel.runtime` |
| `@CmdExecutor` / `@CmdMapping` / `@CmdParam` | `@Command` / `@Subcommand` / `@Arg` |
| `@CmdSender` | optional `@Sender`; a `CommandSender` subtype parameter is inferred as the sender |
| `@CmdTarget(PLAYER/CONSOLE/BOTH)` | `Player` / `ConsoleCommandSender` / `CommandSender` parameter |
| `@ConfigEntity` / `@ConfigEntry` | `@ConfigFile` / `@Entry` |
| `BaseDataEntity<String>` | `Entity<String>` (or `Entity<Long>` for JSON auto-increment) |
| `DataOperator<T>` | `Repository<T, ID>` through `zero.data(Class)` |
| `Query.eq/ne/gt/lt/gte/lte/in` | `Query.Op` on `Query.where/and(column, op, value)`; `first()` maps to `Repository.findFirst(query)`, `exists()` to `exists(query)` |
| `Query.orderByDesc(column)` | `Query.orderByDesc(column)` or `orderBy(column, false)` |
| `Query.like(column, value)` (`START`/`END`/`CONTAINS`) | `Query.Op.LIKE` with `value%`, `%value` or `%value%`; case-insensitive, `_` matches one character |
| `Query.limit(n)` / `Query.offset(n)` | same methods; the window is applied after ordering and before `Repository.page` |
| `@CmdCD(seconds)` | `@Cooldown(seconds)` |
| `@CmdCD(config = X.class, key = "cooldowns.buy")` | `@Cooldown(key = "cooldowns.buy")` plus `builder.cooldown("cooldowns.buy", () -> config.buyCooldown())` |
| `@UsageLimit(SENDER/ALL)` | `@UsageLimit(UsageLimit.Scope.SENDER)` or `@UsageLimit(UsageLimit.Scope.ALL)` includes the console and refuses concurrent work without blocking |
| `@ConfigConverterFor` | `builder.converter(MyType.class, new MyConverter())`; the converter applies to scalars and collection elements |
| `ConfigEntity.save()` | `ConfigModel.save()`; validation runs first and comments/unknown keys survive |
| `@PlayerCache` | same annotation for `Map<UUID, ?>`, `Set<UUID>` and `Map<?, UUID>`; memory-only, no `saveBeforeRemove` |
| `UltiToolsAPI.reload(this)` / `ReloadReport` | `zero.reload()` returns `api.runtime.ReloadReport` |
| `ItemStackUtils.serialize/deserialize` | `Items.encode/encodeAll/decode/decodeAll` |
| `Menu` click-type callbacks | `Button.of(icon, (player, kind) -> ...)` |
| `SlotUtils.toSlotIndex(row, col)` / declarative grid placement | `Menu.Builder.button(row, column, ...)` and `fillBorder(...)` |
| `ItemSpec.Builder#data(Valued)` / `data(NonValued)` | same methods; they are applied but stay out of the JSON snapshot |
| `DataOperator#transaction(Callable<R>)` | `zero.dataStore().transactionReturning(tx -> ...)`; the `Consumer` form stays a separate method |
| `Menu#refresh` | `zero.ui().update(player, menu)` (same row count; title changes reopen) |
| a click that refreshes the menu | `Button.refresh(icon, player -> zero.ui().update(player, next))`; `Button.of` still closes first |
| paginated inventory | `PagedMenu.builder(title, rows, entries)`, with the last row reserved for navigation |
| `Menu.Builder.fill(...)` | same method; fill buttons are inert and keep the menu open |
| menu close/cleanup callback | `Menu.Builder.onClose(Consumer<Player>)` |
| form cancel handling | `Form.Builder.onCancel(Consumer<Player>)` |
| session inspection | `zero.ui().isOpen(player)` / `current(player)` |
| `plugin.getConfig(Class)` | `zero.config(Class)` |
| `TransactionManager` / `@Transactional` | `zero.dataStore().transaction(tx -> ...)`; AOP proxies are not in the core |
| `Messages` / `MessageKey` / `Text` / `Arg` | same names under `com.ultikits.zero.*`; `Text.of(key, args...)` carries deferred arguments |
| `Messages.forEachRecipient` / `sendActionBar` | same methods |
| `Messages#isDefined(MessageKey, Locale)` | `messages.has(key)` / `has(path)` (any loaded locale) |
| `NotificationService#sendTitleNotification` / `sendSubTitleNotification` | `messages.sendTitle(audience, title, subtitle, fadeIn, stay, fadeOut, args...)` with two `Text` values and three `Duration`s |
| `NotificationService#sendBossBarNotification` | not in the core; use `Audience#showBossBar` directly |
| `LocaleResolver` | `api.text.LocaleResolver`, installed through `ZeroBuilder.localeResolver` |
| `@Scheduled` | same name; `periodKey`/`delayKey` resolve through `builder.scheduleTicks(key, zero -> ...)`, which receives the running instance |
| Folia `Bukkit.getScheduler()` / manual `RegionScheduler` / `EntityScheduler` branching | `zero.executors().global()` / `async()` / `region(location)` / `entity(entity)`; `Execution.thenOn(...)` returns to the owning context. `Scheduler` keeps its global/async fire-and-forget surface, and `Handle#execute` covers a resolved player or entity handle |
| `Players.all()` / `Players.online()` | `zero.selection().onlinePlayers()`; `all()` was a synonym and is not mirrored |
| `Players.near(location, radius)` / `Players.withPermission(node)` | `selection.playersNear(location, radius)` / `selection.playersWithPermission(node)` |
| `Players.of(uuid)` / `Entities.of(uuid)` | `selection.player(uuid)` / `selection.entity(uuid)`; check `isPresent()` before acting on the live handle |
| `Entities.near(location, radius)` / `Entities.type(type)` / `Entities.inWorld(world)` | `selection.entitiesNear(location, radius)` / `selection.entitiesOfType(type)` / `selection.entitiesInWorld(world)` |
| `Chunks.inRadius(location, radius)` | `selection.loadedChunksNear(location, radius)`; only loaded chunks are selected |
| `Selection`/`LiveSelection`/`SnapshotSelection`/`SingleSelection`/`Handle`/`ReadOnlyProperty`/`NumericProperty` | same names under `com.ultikits.zero.api.runtime.selection` |
| `@EventListener` | `@Component` plus `Listener` |
| `TempListener.common(Event.class)` / `TempListener.DefaultTempListenerBuilder` | `zero.listener(Event.class)` / `ZeroListener.Builder`; the handler returning `true` still removes the listener |
| `SimpleTempListener` | no static registry; the owning `Zero` instance tracks the listener and removes it at close |
| `@CmdMapping(requireOp = true)` | `@Subcommand(value = "reload", requireOp = true)` |
| `@CmdSuggest` | `ZeroBuilder.suggestion(key, provider)` plus `@Arg(suggest = "key")`; annotation scanning is not mirrored |
| AOP transactions | not in the core; use an explicit `transaction(...)` or a domain service |
| `EconomyUtils` / `TeleportService` / `EmailService` | Keep domain logic in your plugin. See the [cookbook](../cookbook.md). |

Inject `SelectionService` or call `zero.selection()`. Evaluate live selections on the global
thread to avoid `ZERO-5005`. A snapshot freezes membership. Copy the UUIDs or other immutable
values you need before handing work to another thread. A snapshot containing a Bukkit object
does not transfer ownership of that object. See [selection](../../website/content/docs/en/%28documentation%29/guides/selection.md).

## Port a temporary listener

UltiTools' temporary listener builds a one-shot listener for the next matching event. Zero keeps the
builder shape and adds the cleanup that UltiTools left to the caller:

```java
// UltiTools
TempListener listener = TempListener.common(PlayerInteractEvent.class)
        .filter(event -> event.getPlayer().equals(target) && event.getClickedBlock() != null)
        .eventHandler(event -> {
            event.getPlayer().sendMessage(Component.text("Block selected."));
            return true;
        })
        .build();
listener.register();
```

```java
// Zero
ZeroListener listener = zero.listener(PlayerInteractEvent.class)
        .ignoreCancelled(true)
        .filter(event -> event.getPlayer().equals(target) && event.getClickedBlock() != null)
        .expiresAfter(Ticks.ofSeconds(30))
        .eventHandler(event -> {
            event.getPlayer().sendMessage(Component.text("Block selected."));
            return true;
        })
        .build();
listener.register();
```

Differences that matter when porting:

- `TempListener.common(...)` is a static entry. Zero has no static registry: build the listener from
  the `Zero` instance (`zero.listener(...)` or an injected `Zero`) so the instance owns it.
- `register()` must run on the global thread (`ZERO-5001`). A command, a component callback or a
  synchronous event handler already does. `unregister()` and `isRegistered()` run anywhere.
- `Zero.close()` removes every listener that is still registered; a handler that returns `true` and
  an `expiresAfter(...)` deadline remove it earlier. `unregister()` is idempotent and the handle can
  be registered again.
- A filter or handler that throws is logged and ignored instead of propagating into the event
  system. The listener stays registered; keep handlers defensive.
- A component implementing `Listener` is still the right choice for listeners that live as long as
  the plugin. Use the builder only for scoped interactions.

## Port a greeting command

Start with the [HelloZero project](../quickstart.md#2-create-the-plugin). Keep the descriptor,
entry class and message catalog. Replace `HelloCommand.java` with the class below and add
`GreetingConfig.java`, `GreetingService.java` and `Greeting.java` in the same directory.
Each code block is one file. The default scan discovers the command, configuration and service.
The first call to `zero.data(Greeting.class)` opens the entity table.

### HelloCommand.java

```java
package com.example.hellozero;

import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import org.bukkit.command.CommandSender;

@Command(name = "hello", description = "Greet someone")
public final class HelloCommand {
    private final GreetingService service;

    public HelloCommand(GreetingService service) {
        this.service = service;
    }

    @Subcommand("<name>")
    public void hello(CommandSender sender, @Arg("name") String name) {
        service.greet(sender, name);
    }
}
```

### GreetingConfig.java

```java
package com.example.hellozero;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;

@ConfigFile("greetings.yml")
public final class GreetingConfig extends ConfigModel {
    @Entry(path = "history.enabled")
    private boolean history = false;

    public boolean history() {
        return history;
    }
}
```

### GreetingService.java

```java
package com.example.hellozero;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.kernel.runtime.Service;
import com.ultikits.zero.kernel.text.Arg;
import org.bukkit.command.CommandSender;

@Service
public final class GreetingService {
    private final Zero zero;
    private final GreetingConfig config;
    private final Messages messages;

    public GreetingService(Zero zero, GreetingConfig config, Messages messages) {
        this.zero = zero;
        this.config = config;
        this.messages = messages;
    }

    public void greet(CommandSender sender, String name) {
        if (config.history()) {
            zero.data(Greeting.class).save(new Greeting(name));
        }
        messages.send(sender, "hello.greeting", Arg.string("name", name));
    }
}
```

### Greeting.java

```java
package com.example.hellozero;

import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

@Table("greetings")
public final class Greeting extends Entity<String> {
    @Column("name")
    private String name;

    public Greeting() {}

    public Greeting(String name) {
        this.name = name;
    }
}
```

### Verify the port

Build and deploy the shaded plugin to a test server. Run `hello Alex` from the console and
check the greeting. Stop the server, set `history.enabled` to `true` in
`plugins/HelloZero/greetings.yml`, restart and run the command once. After a normal stop,
inspect `plugins/HelloZero/data/greetings.json` for a row containing `Alex` and a generated ID.
Use test names only. The example appends a new row on every call with history enabled.

## Move existing data

Changing imports does not migrate SQL tables or an UltiTools data folder. Plan a separate
export and import for each entity. Record your mapping from legacy IDs to `String` or `Long`,
including references from other tables. Set existing IDs explicitly before saving when they
must be preserved. Rehearse the import into a fresh directory and compare counts, keys, sample
queries and item round trips after restart.

Keep repository operations on the global thread. Budget for synchronous table opens and for
`flush()` and commit to wait for writes. The JSON store can roll back in-memory changes if the
callback throws before commit. A disk failure during commit can leave different files at
different revisions. Stop further writes, preserve the affected files and restore from a
verified backup before retrying. See the [data guide](../../website/content/docs/en/%28documentation%29/guides/data.md) and
[storage limits](../../COMPATIBILITY.md#6-persistence-and-capacity-json-backend-v1).

## Deliberate differences

- Module loading, UltiCloud, `/ul` and `/upm` are not part of Zero.
- `@ConditionalOnConfig`, `@Bean`/`@Configuration`, `@ContextEntry`, `@AsyncCommand(timeout)`/
  `@RunAsync`, `@ExceptionCatch`, class-level `@CmdTarget` and AOP transactions are not in the
  `0.9.0` core; method-level target policy is expressed by the sender parameter type. `@UsageLimit`,
  config-bound `@Cooldown(key=...)` and config-bound `@Scheduled(periodKey=...)` are supported. See
  the [non-goals](../../COMPATIBILITY.md#9-non-goals).
- `ConfigChangeListener` has no listener registry; override `ConfigModel.onReload()` instead. A
  reload hook runs after the new snapshot is installed.
- Data writes are durable only after `flush()` or `close()`; `save()` mutates memory first.
  `zero.dataStore().transaction(tx -> ...)` commits (and flushes) when the callback returns; a table
  first opened with `zero.data(...)` inside the callback joins that transaction.
- Config `@Entry` fields accept `List<T>`/`Set<T>` of the supported scalar types, and all field
  errors are reported together.
- `Entity<String>` assigns UUIDs; `Entity<Long>` assigns 1, 2, 3… per table.
- Equality conditions can use a lazy index. A `key = true` column also enforces uniqueness.
