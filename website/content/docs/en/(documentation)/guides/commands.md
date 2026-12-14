---
title: "Commands"
description: "Build a complete command from routes and arguments to permissions, cooldowns, async work and help."
---

Annotate a Java class with `@Command` and mark its public methods with `@Subcommand`. Zero
compiles the routes at startup and registers them with the command map. Leave those roots out of
`plugin.yml` to avoid name collisions.

This guide builds one command (`/shop`) from a one-method class to a complete command with typed
arguments, permissions, cooldowns, async work and generated help. It assumes you know how to create a
Paper plugin, what a `CommandSender` is, and how to write a normal Java class.

## 1. The smallest useful command

```java
@Command(name = "shop", description = "Open the shop")
public final class ShopCommand {

    @Subcommand("")
    public void root(Player player) {
        player.sendMessage("Welcome to the shop.");
    }
}
```

Three things happen automatically:

1. **Discovery.** `ZeroPlugin` scans the package of your plugin main class. `ShopCommand` is found
   because it is annotated with `@Command`.
2. **Compilation.** Each `@Subcommand` method becomes a route. The empty route `""` is the root, so
   `/shop` without arguments runs `root`.
3. **Injection.** The command class is created by the container, so its constructor can take
   components, services, `Zero`, `Messages`, `Scheduler` and the other registered objects.

You do not need `@Component` on a command class. Declaring `@Command` is enough. The class still
participates in constructor injection.

> With a manual lifecycle, use
> `Zero.builder(this, PaperPlatform.create(this)).command(ShopCommand.class).enable()`.
> With `ZeroPlugin`, use `builder.command(...)` or `builder.scan("com.example.commands")` in
> `configure` for declarations outside the default package.

## 2. Routes are a small language

A `@Subcommand` value is a sequence of literal tokens and argument tokens:

```java
@Subcommand("buy <item> [amount]")
```

| Token | Meaning | Example |
| --- | --- | --- |
| `buy` | Literal; must match exactly, case-insensitively | `/shop buy` |
| `<item>` | Required argument | Must be present |
| `[amount]` | Optional argument | May be omitted |
| `<item...>` | Greedy argument; consumes the rest of the line | `diamond sword` |
| `[item...]` | Greedy optional argument | May be empty |
| `""` | The root route | `/shop` |

Rules that are easy to get wrong:

- **Literal tokens are lowercase by convention.** The compiler accepts ASCII letters, digits, `_`
  and `-`; it lowercases the root name. Do not put spaces inside a token.
- **A non-greedy optional argument needs a default.** `[amount]` without
  `defaultValue = "1"` is a declaration error. A greedy optional (`[item...]`) may be empty and needs
  no default. The default is parsed with the same argument parser.
- **A greedy argument must be the last token** and its Java type must be `String[]`, `List` or
  `Text`.
- **A non-greedy argument cannot use a greedy type.** `String[] item` must be declared `item...`.
- **A literal cannot follow an argument.** `buy <item> extra` is invalid; put literals before
  arguments.
- **A required argument cannot follow an optional one.** `[amount] <item>` is invalid.
- **Argument names must be unique within a route.**
- **Route paths must be unique.** The path is the sequence of literal tokens. Both `buy <item>`
  and `buy <item> [amount]` compile to `buy`, so declare one route with a default.
- **A route method must be `public`, non-static and return `void`.** The compiler reports each
  violation instead of failing at runtime.

The compiler validates the entire class before anything is registered, so a typo in one route stops
activation with an aggregated error rather than leaving half a command behind.

## 3. Who ran the command?

A parameter whose type is a `CommandSender` subtype and that is not annotated with `@Arg` is the
sender:

```java
@Subcommand("buy <item>")
public void buy(Player player, @Arg("item") Material item) { ... }
```

| Parameter type | The route becomes |
| --- | --- |
| `Player` | Player-only |
| `ConsoleCommandSender` | Console-only |
| `CommandSender` | Anyone |
| another `CommandSender` subtype | Checked with `isInstance` |

`@Sender` makes the intent explicit and is optional. Use
`@Arg("target") Player target` to bind an online player by name. Keep `@Sender` and `@Arg` on
separate parameters.

`CommandContext` is a special parameter that gives you the invocation details:

```java
@Subcommand("buy <item>")
public void buy(CommandContext context, @Arg("item") Material item) {
    CommandSender sender = context.sender();
    Player player = context.player();      // null for the console
    String label = context.label();        // "shop" or the alias used
    String route = context.route();        // "buy"
}
```

Use `CommandContext` when you need the raw input or the label; use a `Player`/`CommandSender`
parameter for the common case.

## 4. Arguments: built-ins, defaults and suggestions

### Built-in types

| Java type | Accepts | Notes |
| --- | --- | --- |
| `String` | Any token | |
| `int`, `long`, `double`, `float` | Numbers | Invalid input is a binding error, not a crash |
| `boolean` | `true`/`false`, `on`/`off`, `yes`/`no`, `1`/`0` | Case-insensitive |
| enum | Constant name | Case-insensitive |
| `UUID` | UUID text | |
| `Player` | Online player name | Fails when the player is offline |
| `OfflinePlayer` | Name | Uses the Bukkit name lookup. For UUID input, declare `UUID` |
| `World` | Loaded world name | |
| `Material` | Bukkit material name | Invalid names are reported |
| `NamespacedKey` | `namespace:key` | |
| `Duration` | `100ms`, `30s`, `5m`, `2h`, `3d` | One unit per token; no `1h30m` |
| `Ticks` | `20t` or `20` | Minecraft ticks (20 per second) |
| `Text` | Greedy text | Must be declared with `...` |
| `String[]`, `List` | Greedy text | Must be declared with `...` |

### Defaults and optionals

```java
@Subcommand("buy <item> [amount]")
public void buy(Player player,
                @Arg(value = "item", suggest = "materials") Material item,
                @Arg(value = "amount", defaultValue = "1") int amount) {
    ...
}
```

`defaultValue` is the source text the parser receives when the argument is omitted. For a numeric
default, write `"1"`. For an enum, write the constant name. A default that cannot be parsed is a
binding error when a sender omits the argument. A missing default is caught at activation.

### Suggestions

`@Arg(suggest = "...")` attaches tab completion:

- `players` — online player names
- `worlds` — loaded world names
- `materials` — material names
- `booleans` — `true` and `false`
- a key registered with `builder.suggestion("homes", provider)`.

```java
builder.suggestion("homes", (sender, prefix) ->
        homes.names(sender).stream()
                .filter(name -> name.regionMatches(true, 0, prefix, 0, prefix.length()))
                .toList());
```

Providers receive the sender and the prefix as typed, so they can tailor results to permissions. Zero then applies a case-insensitive prefix filter.

### Custom argument types

Implement `ArgumentType<T>` and register it once:

```java
builder.argument(Money.class, Money::parse);
```

```java
@Subcommand("pay <target> <amount>")
public void pay(@Sender Player sender,
                @Arg(value = "target", suggest = "players") Player target,
                @Arg("amount") Money amount) { ... }
```

`parse` receives one token. Throw an exception to reject it; the command layer turns that into a
binding error and does not run the method. A custom parser is also used for `defaultValue`.

## 5. Permissions and operators

```java
@Command(name = "shop", permission = "shop.use", description = "Buy and sell")
public final class ShopCommand {

    @Subcommand(value = "reload", permission = "shop.admin", requireOp = true)
    public void reload(CommandSender sender) { ... }
}
```

- The root permission gates every route that does not declare its own.
- A route permission **replaces** the root permission; it is not additive.
- `requireOp = true` requires operator status **in addition** to the permission. If the root
  requires operator status, no route can turn that requirement off.
- Help and tab completion hide routes the sender cannot use. A player without `shop.admin` does not
  see `/shop reload` at all.
- Declare a single sender parameter. Use `Player` for player-only routes and `CommandSender`
  for routes that also accept the console.

## 6. A complete command class

Use this in place of the minimal command. It previews an order and gives operators a reload
route. The preview validates the requested quantity before replying. Put the file in
your plugin package and keep the package declaration above the imports.

```java
import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Cooldown;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

@Command(name = "shop", permission = "shop.use", description = "Preview an order")
public final class ShopCommand {
    private final Zero zero;

    public ShopCommand(Zero zero) {
        this.zero = zero;
    }

    @Subcommand("buy <item> [amount]")
    @Cooldown(3)
    public void buy(Player player,
                    @Arg(value = "item", suggest = "materials") Material item,
                    @Arg(value = "amount", defaultValue = "1") int amount) {
        if (!item.isItem() || amount < 1 || amount > 64) {
            player.sendMessage("Choose an item and a quantity from 1 to 64.");
            return;
        }
        player.sendMessage("Preview: " + amount + " x " + item.name());
    }

    @Subcommand(value = "reload", permission = "shop.admin", requireOp = true)
    public void reload(CommandSender sender) {
        var report = zero.reload();
        sender.sendMessage("Reloaded " + report.configs() + " configs. Failures: "
                + report.failures().size());
        report.failures().forEach(d -> zero.logger().warning(d.format()));
    }
}
```

Grant `shop.use` to the player testing the preview. With no root method, `/shop` opens
generated help. The reload route requires both `shop.admin` and operator status. The
[Data guide](./data.md) implements the order and wallet changes behind an actual purchase.

## 7. Cooldowns

```java
@Subcommand("buy <item>")
@Cooldown(3)   // three seconds
public void buy(Player player, @Arg("item") Material item) { ... }
```

- A cooldown is **per sender, per command, per route**.
- It is stamped after binding and before the method runs. A parse error consumes no time,
  but a business-rule rejection inside the method still uses the cooldown.
- A rejected invocation sends `command.cooldown` with the `seconds` placeholder.
- `@Cooldown(0)` or a negative value is rejected; use `@Cooldown(key = "...")` for a configurable
  duration:

```java
@Subcommand("buy <item>")
@Cooldown(key = "shop.buy-cooldown")
public void buy(Player player, @Arg("item") Material item) { ... }
```

```java
@Override
protected void onZeroEnabled(Zero zero) {
    this.config = zero.config(ShopConfig.class);
}

@Override
protected void configure(ZeroBuilder builder) {
    builder.cooldown("shop.buy-cooldown", () -> config.buyCooldownSeconds());
}
```

Here `config` is a `ShopConfig` field on the plugin and `buyCooldownSeconds()` is an application getter.
The provider is read on **every invocation that reaches the cooldown check**, so a reload applies immediately. A value of zero or
less disables the cooldown for that call. The field is assigned in `onZeroEnabled`, after binding but
before any command can run.

## 8. Usage limits

`@UsageLimit` prevents a second invocation while one is in flight:

```java
@Subcommand("rebuild")
@UsageLimit(UsageLimit.Scope.SENDER)   // one per sender
public void rebuild(CommandSender sender) { ... }

@Subcommand("recount")
@UsageLimit(UsageLimit.Scope.ALL)      // one across every sender
public void recount(CommandSender sender) { ... }
```

A refusal sends `command.busy` and returns immediately; it is not queued. Use it for expensive work
that must not run twice, not as a general lock. The guard is released in a `finally` block, so a
throwing command does not leave the route stuck.

## 9. Asynchronous commands

On Paper, synchronous routes run on the server thread. For a blocking export, inject
`Scheduler` and `Messages` and prepare immutable data on the server thread before starting work.
In this example `writeCsv()` operates only on an already prepared copy. An `@Async` route runs
on a worker.

```java
@Subcommand("export")
@Async
public void export(@Sender CommandSender sender) {
    Path file = writeCsv();                        // safe: blocks; no server state
    scheduler.sync(() -> messages.send(sender, Text.plain("Wrote " + file)));
}
```

Facts that matter:

- The player who ran the command receives `command.processing` before the async work starts.
- The arguments are bound **before** the async task starts, so the method body already has typed
  values.
- A failure is logged with `ZERO-1106` and the sender receives `command.error` **back on the server
  thread**.
- Never call `world.setBlock`, `player.getInventory()`, UI or selection from the async body. Move
  Paper work through `scheduler.sync(...)`. On [Folia](../advanced/folia-and-regions.md),
  this reaches the global thread only. Respect player and region ownership separately.

## 10. Help, tab completion and failure receipts

- `/shop` with no route sends the generated help.
- `/shop help` sends it too, unless you declare your own `help` route. A declared help route takes
  precedence.
- Help lines are filtered by permission, OP status and sender type.
- Tab completion lists literals and suggestions for the current segment; it hides routes the sender
  cannot use.
- A binding failure sends `command.error` with the code and a short message; it is not logged as an
  execution failure.
- An exception from your method is logged with `ZERO-1106` and the sender receives `command.error`.

See the [framework message keys](../advanced/compatibility.md) for the catalog paths and
placeholders to override.

## 11. What happens under the hood

During activation Zero merges explicit declarations with scanned classes and constructs command
instances through the container. The installer compiles the routes and checks for name collisions
before registering roots with the command map. Closing Zero disables those roots.

At invocation:

```text
/… → route match → sender/OP/permission check → argument binding
   → usage-limit acquire → cooldown check → method invocation → release
```

The order explains three behaviours: a permission failure does not consume a cooldown; a binding
failure does not consume a cooldown; a busy refusal does not consume a cooldown either.

## 12. Common mistakes

| Symptom | Cause | Fix |
| --- | --- | --- |
| `ZERO-1101` duplicate route | Two methods compile to the same path | Rename one route or merge them |
| `ZERO-1102` non-public subcommand | Method is private/protected | Make it `public` |
| `ZERO-1103` argument cannot be parsed | Bad user input or a default that does not parse | Fix the input or the type/default |
| `ZERO-1104` sender mismatch | Console ran a player-only route | Use `Player` only for player routes |
| `ZERO-1105` permission denied | Missing permission or OP | Grant it or adjust the route |
| `ZERO-1106` execution failed | The method threw | Inspect the logged cause |
| Command does nothing | Class was never declared or discovered | Register the class or scan its package |
| Optional argument rejected at activation | No `defaultValue` | Add one |
| Greedy argument rejected | Wrong type or missing `...` | Use `String[]`/`List`/`Text` with `...` |
| Unknown suggestion key at activation | No matching provider | Register it with `builder.suggestion` |

## 13. How to verify it

Before shipping a command:

1. Run `/shop`, `/shop help`, `/shop buy diamond`, `/shop buy diamond 3`, `/shop buy`.
2. Tab-complete every segment as a player and as the console.
3. Run with and without the permission; run `reload` as a non-OP and as an OP.
4. Trigger a cooldown twice and check the `seconds` value.
5. If you added an async route, confirm the receipt arrives on the main thread.
6. Restart the server to test command tree changes. `zero.reload()` leaves the tree intact.

For the service behind the command, test the service directly in JUnit. A command method is a thin
adapter: validate its arguments in one test and keep the business rules in a component you can call
without a server. If you want an integration test, run MockBukkit, enable the plugin and dispatch the
command; keep those tests few and focused on wiring.

## 14. Next

- [Messages](./messages.md) for the `Text` values the command sends.
- [Configuration](./configuration.md) for permission names and cooldown periods in YAML.
- [Menus and dialogs](./menus-and-dialogs.md) to add a shop screen.
- [Commands API reference](../../api-reference/commands.mdx) for the complete element list.
