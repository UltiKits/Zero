---
title: "Error handling"
description: "Read ZERO-* codes, understand aggregated activation errors and recover from a failed reload."
---

Find the failing phase first. During activation, look for a `ZeroException` in the server log.
For commands, compare the sender’s receipt with the log. After a reload, inspect both the report
and catalog warnings. Use the [error catalog](../../development/error-codes.md) for the trigger
and fix associated with a specific code.

## 1. Where errors come from

| Phase | What can fail | What you see |
| --- | --- | --- |
| Discovery | A class cannot load, a declaration is malformed | `ZeroException` with diagnostics, during `enable()` |
| Validation | Duplicate routes, missing beans, invalid config, bad `@PlayerCache` shape | A `ZeroException`, sometimes with several diagnostics |
| Activation | A component constructor or `@PostConstruct` throws | `ZeroException`; already-created objects are rolled back |
| Command binding | Bad argument, sender mismatch, permission denial | A receipt to the sender; not an activation failure |
| Command execution | Your method throws | `ZERO-1106` logged, `command.error` receipt |
| Runtime data | Corrupt file, write failure, lock conflict | A log entry or exception with a `ZERO-3xxx` code |
| Signals | Off-thread write, dependency violation, effect failure | `ZERO-42xx` |
| Lifecycle | Off-thread close, use after close | `ZERO-5xxx` |
| Reload | Config validation or hook, timing provider, catalog | Report for model and timing failures, log for catalog warnings |

Builder arguments and repeated registrations can also throw `IllegalArgumentException`
before activation. Missing platform declarations on a plugin can cause `IllegalStateException`.
Check the outer exception even when no diagnostic code appears.

## 2. Reading an aggregated exception

`ZeroPlugin` propagates startup failures to the server. Several errors from one validation
pass may appear in the same exception. For example, two invalid fields in one document
can produce this output.

```text
2 declaration error(s):
ZERO-2102 plugins/UltiShop/config.yml:shop.max-items: expected 1..64, got 128
ZERO-2102 plugins/UltiShop/config.yml:shop.name: must not be empty
```

Read the exception message once, or use `diagnostics()` to inspect its entries in code.

Read it as a work list:

1. **Code** — the segment tells you the area (`1xxx` declaration, `2xxx` config, `3xxx` data,
   `4xxx` container, `42xx` signals, `5xxx` lifecycle).
2. **Location** — the class/method or `file:path` that owns the problem.
3. **Message** — the specific rule. It is written to be actionable, not to be searched for.
4. **Count** — fix all listed issues. Later validation steps may surface further issues on restart.

For an aggregate, `code()` returns the first diagnostic’s code or `ZERO-1100` for an empty
aggregate. A directly constructed exception such as a lifecycle failure keeps its specific
code even when `diagnostics()` is empty.

## 3. A diagnosis walkthrough

### The plugin does not enable

1. Read the exception and its cause. Aggregates start with `N declaration error(s)`.
2. Fix every listed path. If a code is not familiar, look it up in
   [Error codes](../../development/error-codes.md).
3. Restart. Activation is all-or-nothing; there is no partial instance to clean up.
4. `ZERO-5003` (unsupported server) is planned, not emitted today: an unsupported Paper API
   fails while the platform class loads, so check the server version and the artifact.
5. A `ZERO-5004` catalog warning alone allows activation. Check for a separate startup exception.

### A command returns an error receipt

1. The receipt carries a code and a short message. `ZERO-1104` means sender/target mismatch;
   `ZERO-1105` means permission; `ZERO-1103` means the input did not parse.
2. These are **not** logged as execution failures. Check the command declaration and the sender.
3. `ZERO-1106` can come from a command method or a cooldown provider. The cause is in the log; the sender only gets the receipt.
4. Reproduce with the same sender type (player versus console). Sender inference depends on the
   parameter type.

### A reload fails

1. `zero.reload()` returns a `ReloadReport`; inspect `failures()`.
2. A model that fails validation keeps its previous values. A failed `onReload` hook runs
   after installation and leaves the new values in place. Invalid YAML keeps the previous
   catalogs, while a missing catalog directory clears them. Check the log for `ZERO-5004`.
3. Fix the file, run reload again. No restart is needed for a successful document.
4. If a key-bound schedule did not change, its provider may have failed; the report contains a
   diagnostic and the old schedule is kept.

### A table is empty after start

1. Look for `ZERO-3102`: the file was corrupt and has been quarantined as
   `<table>.json.corrupt-<timestamp>`.
2. For `ZERO-3103` check disk space and permissions. For `ZERO-3104` check writer latency.
   Neither proves a transaction was rolled back. Preserve the files and reconcile affected
   rows before retrying the operation.
3. Look for `ZERO-3106`: another store already owns the directory (a second plugin instance, or a
   previous server process still running).
4. Check the configured data directory, plugin name, table name and expected file before
   writing into an unexpectedly empty table.

### A signal fails

- `ZERO-4202`: a write, computed read or effect ran off the global thread. Hop with
  `scheduler.sync(...)`.
- `ZERO-4204`: an illegal operation during an evaluation — a computed wrote a signal, an effect
  created a node, or a `Ref` was used after its evaluation. Move the operation outside.
- `ZERO-4201`: a child scope depends on a sibling or descendant. Keep the dependency in the same
  scope or an ancestor.
- `ZERO-4206`: effects kept invalidating after 100 rounds. Break the loop; `peek()` the value that
  must not create a dependency.

## 4. Recovering by phase

### Activation

Fix every diagnostic and restart. Rollback released tasks, listeners, components, signals, the data
store and the platform, so there is no partial state to chase.

### Runtime command

The sender gets `command.error` (or an overridden catalog key). The plugin keeps running. If the
failure is a bug, fix the method; if it is expected, catch the domain exception inside the method and
send a domain message instead. Do not catch and swallow: the sender then sees nothing and the log
loses the context.

### Reload

A reload can succeed for one model and fail for another. Log each diagnostic and distinguish
validation failures from hook failures. Check the log separately for catalog problems.

### Shutdown

`Zero.close()` runs on the global thread, cancels tasks, unregisters listeners, closes components,
disposes signals, flushes the data store and closes the platform. It is idempotent; a second call
does nothing. Work scheduled after close fails with `ZERO-5002`.

## 5. Logging conventions

- Log through the injected `Logger`; it is the plugin-scoped logger with the plugin name.
- Never call `Bukkit.getLogger()`, `System.out` or `printStackTrace()`.
- Never log passwords, tokens, chat content, full file paths or IP addresses.
- A log line carries `[UltiKits Zero] <CODE> <message>`. Framework lines already do; your own
  warnings should include enough context to find the object (player UUID, table name, route) without
  leaking personal data.
- A new runtime failure needs a catalog code, a trigger test and a fix note. The catalog gate fails
  if a code literal in production source is not listed.

## 6. Error handling in your own code

This variant assumes a shop service that throws an application-defined `InsufficientFunds`
exception with a `missing()` amount. Qualify the text argument to distinguish it from `@Arg`.

```java
@Subcommand("buy <item> [amount]")
public void buy(Player player,
                @Arg("item") Material item,
                @Arg(value = "amount", defaultValue = "1") int amount) {
    try {
        shops.buy(player, item, amount);
    } catch (InsufficientFunds failure) {
        messages.send(player, messages.key("shop.no-funds"),
                com.ultikits.zero.kernel.text.Arg.number("missing", failure.missing()));
    }
    // Let unexpected exceptions propagate: the command layer logs ZERO-1106
    // and sends command.error with the code and a short message.
}
```

Rules:

- Catch **expected domain failures** and translate them into a catalog message.
- Let unexpected exceptions propagate; the framework adds context and a receipt.
- Do not catch `ZeroException` to hide an activation failure; the plugin would start half-wired.
- Avoid automatically retrying a non-idempotent command. `@UsageLimit` only prevents concurrent
  executions. Use a persistent request ID if you need to detect later duplicates.
- A transaction rollback on a thrown exception is automatic; do not catch inside the callback unless
  you intend to commit a partial result.

## 7. Testing failure paths

Test the failure, not only the happy path:

- **Activation:** load the plugin with a deliberately invalid declaration and assert
  `ZeroException.diagnostics()` contains the expected code and path.
- **Command binding:** invoke the route with a bad argument; assert the sender receives
  `command.error` and the method did not run.
- **Command execution:** make the service throw; assert `ZERO-1106` is logged and the receipt is
  sent.
- **Reload:** write an invalid config, call `reload()`, assert `successful()` is false and the old
  value is still in effect.
- **Data:** in a disposable test folder, truncate a fixture, open the table and assert `ZERO-3102`, the table is empty and the quarantined
  file exists.
- **Signals:** write from a non-global thread in a test with a thread guard that returns false;
  assert `ZERO-4202`.

Keep at least one test per failure class you own. `ZeroException.code()` and
`diagnostics()` are for assertions; the human message is not a stable API.

## 8. Common mistakes

| Mistake | Consequence | Fix |
| --- | --- | --- |
| Catching `Exception` around `enable()` and continuing | A half-wired plugin | Let activation fail; fix declarations |
| Catching and ignoring a command exception | The sender sees nothing | Translate expected failures; propagate the rest |
| Logging and rethrowing the same error | Duplicate lines | Log once at the boundary |
| Using the message text as a stable key | Messages change | Match on `code()` |
| Treating `diagnostics()` as one item | Fixing one error at a time | Iterate the full list |
| Calling `close()` from an async thread | `ZERO-5001` | Close on the global thread |
| Assuming every reload failure rolls back all models | Data/logic mismatch | Inspect `ReloadReport.failures()` and the server log |

## 9. Where to look

- [Error codes](../../development/error-codes.md) — the full `ZERO-*` catalog, segments and status.
- [Compatibility policy](../advanced/compatibility.md) — reload semantics and reserved keys.
- [Lifecycle and rollback](../core-concepts/lifecycle.md) — what rollback releases.
- [Runtime and threading](../core-concepts/runtime-and-threading.md) — why a call needs the global
  thread.
- [Commands](./commands.md) — the receipts a command produces.
- [Data](./data.md) — corruption, locking and write failures.
