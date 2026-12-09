# Migrating an UltiTools module to UltiKits Zero

This page supersedes the illustrative appendix B in the seed design. The seed remains the intent
record; this page is the compiling, `0.5.0` API.

## Before and after

| UltiTools | Zero `0.5.0` |
| --- | --- |
| `UltiToolsPlugin` / `@UltiToolsModule` | a normal `JavaPlugin` plus `Zero.builder(this, platform)`. |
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
| `@UsageLimit(SENDER/ALL)` | same annotation and scopes; the console is always included and a refusal never blocks |
| `@ConfigConverterFor` | `builder.converter(MyType.class, new MyConverter())`; the converter applies to scalars and collection elements |
| `ConfigEntity.save()` | `ConfigModel.save()`; validation runs first and comments/unknown keys survive |
| `@PlayerCache` | same annotation for `Map<UUID, ?>`, `Set<UUID>` and `Map<?, UUID>`; memory-only, no `saveBeforeRemove` |
| `UltiToolsAPI.reload(this)` / `ReloadReport` | `zero.reload()` returns `api.runtime.ReloadReport` |
| `ItemStackUtils.serialize/deserialize` | `Items.encode/encodeAll/decode/decodeAll` |
| `Menu` click-type callbacks | `Button.of(icon, (player, ClickKind) -> ...)` |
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
| `NotificationService#sendTitleNotification` / `sendSubTitleNotification` | `messages.sendTitle(audience, title, subtitle[, times], args...)`; the trailing arguments are `fadeIn`, `stay`, `fadeOut` `Duration`s |
| `NotificationService#sendBossBarNotification` | not in the core; use `Audience#showBossBar` directly |
| `LocaleResolver` | `api.text.LocaleResolver`, installed through `ZeroBuilder.localeResolver` |
| `@Scheduled` | same name; `periodKey`/`delayKey` resolve through `builder.scheduleTicks(key, zero -> ...)`, which receives the running instance |
| `@EventListener` | `@Component` plus `Listener` |
| `@CmdMapping(requireOp = true)` | `@Subcommand(requireOp = true)` |
| `@CmdSuggest` | `ZeroBuilder.suggestion(key, provider)` plus `@Arg(suggest = "key")`; annotation scanning is not mirrored |
| AOP transactions | not in the core; use an explicit `transaction(...)` or a domain service |
| `EconomyUtils` / `TeleportService` / `EmailService` | not in the core; see `docs/cookbook.md` |

## Compiling example

```java
public final class DemoPlugin extends ZeroPlugin {
    @Override
    protected Platform platform() {
        return UniversalPlatform.create(this);   // or new PaperPlatform(this) / new FoliaPlatform(this)
    }

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.demo");
    }
}

@Command(name = "demo", description = "Demo command")
public final class DemoCommand {
    private final DemoService service;

    public DemoCommand(DemoService service) {
        this.service = service;
    }

    @Subcommand("hello <name>")
    public void hello(Player player, @Arg("name") String name) {
        service.hello(player, name);
    }

    @Subcommand("give <target> <name>")
    public void give(CommandSender sender, @Arg("target") Player target, @Arg("name") String name) {
        service.hello(target, name);
    }
}

@ConfigFile("config/demo.yml")
public final class DemoConfig extends ConfigModel {
    @Entry(path = "greeting")
    private String greeting = "Hello";

    public String greeting() {
        return greeting;
    }
}

@Table("demo_greetings")
public final class Greeting extends Entity<String> {
    @Column("name")
    private String name;

    public Greeting() {}

    public Greeting(String name) {
        this.name = name;
    }
}

@Service
public final class DemoService {
    private final Zero zero;
    private final DemoConfig config;
    private final Messages messages;

    public DemoService(Zero zero, DemoConfig config, Messages messages) {
        this.zero = zero;
        this.config = config;
        this.messages = messages;
    }

    public void hello(Player player, String name) {
        zero.data(Greeting.class).save(new Greeting(name));
        messages.send(player, messages.key("demo.hello"), Arg.string("name", name));
    }

    @Scheduled(delay = 5, period = 10)
    public void heartbeat() {
        // periodic work
    }
}
```

## Deliberate differences

- Module loading, UltiCloud, `/ul` and `/upm` are not part of Zero.
- `@ConditionalOnConfig`, `@Bean`/`@Configuration`, `@ContextEntry`, `@AsyncCommand(timeout)`/
  `@RunAsync`, `@ExceptionCatch`, class-level `@CmdTarget` and AOP transactions are not in the
  `0.5.0` core; method-level target policy is expressed by the sender parameter type. `@UsageLimit`,
  config-bound `@Cooldown(key=...)` and config-bound `@Scheduled(periodKey=...)` are supported. See
  the non-goals in `COMPATIBILITY.md`.
- `ConfigChangeListener` has no listener registry; override `ConfigModel.onReload()` instead. A
  reload hook runs after the new snapshot is installed.
- Data writes are durable only after `flush()` or `close()`; `save()` mutates memory first.
  `zero.dataStore().transaction(tx -> ...)` commits (and flushes) when the callback returns; a table
  first opened with `zero.data(...)` inside the callback joins that transaction.
- Config `@Entry` fields accept `List<T>`/`Set<T>` of the supported scalar types, and all field
  errors are reported together.
- `Entity<String>` assigns UUIDs; `Entity<Long>` assigns 1, 2, 3… per table.
- Query ordering operators scan the in-memory table; only equality uses the index.
