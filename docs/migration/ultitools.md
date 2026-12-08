# Migrating an UltiTools module to UltiKits Zero

This page supersedes the illustrative appendix B in the seed design. The seed remains the intent
record; this page is the compiling, `0.3.0` API.

## Before and after

| UltiTools | Zero `0.3.0` |
| --- | --- |
| `UltiToolsPlugin` / `@UltiToolsModule` | a normal `JavaPlugin` plus `Zero.builder(this)` |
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
| `ItemStackUtils.serialize/deserialize` | `Items.encode/encodeAll/decode/decodeAll` |
| `Menu` click-type callbacks | `Button.of(icon, (player, ClickKind) -> ...)` |
| `Menu#refresh` | `zero.ui().update(player, menu)` (same row count; title changes reopen) |
| menu close/cleanup callback | `Menu.Builder.onClose(Consumer<Player>)` |
| `plugin.getConfig(Class)` | `zero.config(Class)` |
| `TransactionManager` / `@Transactional` | `zero.dataStore().transaction(tx -> ...)`; AOP proxies are not in the core |
| `Messages` / `MessageKey` / `Text` / `Arg` | same names under `com.ultikits.zero.*`; `Text.of(key, args...)` carries deferred arguments |
| `Messages.forEachRecipient` / `sendActionBar` | same methods |
| `LocaleResolver` | `game.text.LocaleResolver`, installed through `ZeroBuilder.localeResolver` |
| `@Scheduled` | same name, literal delay/period |
| `@EventListener` | `@Component` plus `Listener` |
| `@CmdMapping(requireOp = true)` | `@Subcommand(requireOp = true)` |
| `@CmdSuggest` | `ZeroBuilder.suggestion(key, provider)` plus `@Arg(suggest = "key")`; annotation scanning is not mirrored |
| `@PlayerCache` / AOP transactions | not in the core; use a `Map` + listener, an explicit `transaction(...)`, or a domain service |
| `EconomyUtils` / `TeleportService` / `EmailService` | not in the core; see `docs/cookbook.md` |

## Compiling example

```java
public final class DemoPlugin extends ZeroPlugin {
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
- `@ConditionalOnConfig`, `@Bean`/`@Configuration`, `@ContextEntry`, `@UsageLimit`,
  `@AsyncCommand(timeout)`/`@RunAsync`, `@ExceptionCatch`, class-level `@CmdTarget` and AOP
  transactions are not in the `0.3.0` core; method-level target policy is expressed by the sender
  parameter type. See the non-goals in `COMPATIBILITY.md`.
- Data writes are durable only after `flush()` or `close()`; `save()` mutates memory first.
  `zero.dataStore().transaction(tx -> ...)` commits (and flushes) when the callback returns; a table
  first opened with `zero.data(...)` inside the callback joins that transaction.
- Config `@Entry` fields accept `List<T>`/`Set<T>` of the supported scalar types, and all field
  errors are reported together.
- `Entity<String>` assigns UUIDs; `Entity<Long>` assigns 1, 2, 3… per table.
- Query ordering operators scan the in-memory table; only equality uses the index.
