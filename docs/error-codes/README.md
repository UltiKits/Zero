# Error codes

Status: active. Baseline: `0.9.0`. Owner: diagnostics owner. Review: every new code and
every release.

Look up the code from the exception, command response or server log. For a failed startup
without a code, begin with [first-run checks](../../website/content/docs/en/%28documentation%29/getting-started/troubleshooting.md).
The [error handling guide](../../website/content/docs/en/%28documentation%29/guides/errors.md) covers recovery and test cases.

## Read a failure

- **During activation**, an aggregate `ZeroException` lists the problems found in that validation
  pass. Its `code()` is the first diagnostic's code. Read every entry in `diagnostics()`.
  Each `Diagnostic.format()` includes the code, location and detail. Later passes may report
  additional problems after a restart.
- **During a command**, check the sender, permission and argument types before debugging business
  logic. Execution failures carry `ZERO-1106`. Look in the server log for the cause.
- **After a reload**, inspect `ReloadReport.failures()` for config and timing errors. Check the
  server log separately for catalog warnings. See [reload behavior](../../COMPATIBILITY.md#5-reload-semantics).
- **After a storage error**, pause writes and preserve a copy of the affected files.
  Check [data recovery](../../website/content/docs/en/%28documentation%29/guides/data.md) before replaying an operation.

## Format and logging

Use the injected plugin logger. Framework log entries often include `[UltiKits Zero]`.
Keep credentials, chat content, private paths, IPs and player data out of public reports.
Match on the stable code when writing assertions. The wording can change.

The [code definitions](../../kernel/src/main/java/com/ultikits/zero/kernel/runtime/ErrorCode.java)
and this table are reviewed together. Each active row names a relevant test. A planned row
reserves a code for a future check. The repository policy test checks uniqueness, segment,
required fields, test name format and coverage of literal codes in production sources.

## Segments

| Segment | Area | Typical causes |
| --- | --- | --- |
| `ZERO-1xxx` | declaration and registration | duplicate routes, unknown argument types, sender/target mismatch, late registration |
| `ZERO-2xxx` | configuration | duplicate key spellings, validation failures, unwritable files |
| `ZERO-3xxx` | data | illegal table names, corrupt files, atomic-write failures, flush timeouts |
| `ZERO-41xx` | container | circular dependencies, ambiguous implementations, inaccessible constructors |
| `ZERO-42xx` | reactive state | signal dependencies, thread confinement, disposal, illegal operations, effect failures, unsettled updates |
| `ZERO-5xxx` | lifecycle and environment | off-thread close, use after close, execution scheduling or callbacks, unsupported Paper version, missing catalog |

## Catalog

| Code | Status | Summary | Trigger | Fix | Test |
| --- | --- | --- | --- | --- | --- |
| `ZERO-1100` | active | Declaration validation failed | Discovery failed or an aggregate lacks a specific diagnostic | Inspect the cause and the plugin JAR location. For aggregates, read every diagnostic | ErrorCodeTest, ExceptionTest |
| `ZERO-1101` | active | Duplicate command route | A route conflicts with another declaration or the command map rejects a root | Check names, aliases and descriptor entries | CommandCompilerTest, BukkitCommandInstallerTest |
| `ZERO-1102` | active | Non-public subcommand | A command method is not public | Make the method public | CommandCompilerTest |
| `ZERO-1103` | active | Argument cannot be parsed | Input does not match the declared argument type | Correct the value or the usage | CommandCompilerTest |
| `ZERO-1104` | active | Sender or target mismatch | Console runs a player-only command, or the target does not exist | Use the correct sender or target | ZeroIntegrationTest, BukkitCommandInstallerTest |
| `ZERO-1105` | active | Permission denied | The sender lacks the route permission or is not an operator | Grant the permission or use an allowed sender | ZeroIntegrationTest |
| `ZERO-1106` | active | Command execution failed | A command method or cooldown provider threw an exception | Inspect the logged cause and fix the method | ZeroIntegrationTest, BukkitCommandInstallerTest |
| `ZERO-1201` | active | Command registered after activation | A command is added after the activation window | Declare it before `enable()` and restart | BukkitCommandInstallerTest |
| `ZERO-2101` | active | Duplicate configuration key | A path has nested and flat spellings or a save would overwrite a section | Use one spelling and keep sections distinct from scalar paths | YamlConfigBinderTest |
| `ZERO-2102` | active | Configuration validation failed | A field violates a range, pattern, size or nullability constraint, or the file cannot be parsed | Fix the value or the constraint | YamlConfigBinderTest, ZeroIntegrationTest |
| `ZERO-2103` | active | Configuration file not writable | The file or directory denies writes, including a failed `ConfigModel.save()` | Fix permissions or the path | YamlConfigBinderTest |
| `ZERO-3101` | active | Illegal table name | A table name is empty or contains characters outside `[a-z0-9_]` | Rename the table | DataStoreTest |
| `ZERO-3102` | active | Data file is corrupt | Opening a table detects an unreadable or corrupt file | Preserve the quarantined `.corrupt-*` copy. Stop the plugin, verify a repaired file or backup, then restore it before reopening | DataStoreTest |
| `ZERO-3103` | active | Atomic write failed | The temporary file cannot be written or renamed | Check disk space and permissions | DataStoreTest |
| `ZERO-3104` | active | Data write timed out | A flush exceeded the configured timeout | Check writer latency and confirm the persisted state before retrying | DataStoreTest |
| `ZERO-3105` | active | Entity declaration is invalid | An entity lacks `@Table`, uses an unsupported column type or declares duplicate columns | Fix the entity class | DataStoreTest |
| `ZERO-3106` | active | Data store is already in use | A second store opened the same data directory | Identify the running owner and close it normally, or assign a separate directory | DataStoreTest |
| `ZERO-4101` | active | Circular dependency | The container found a constructor or field cycle | Break the cycle with a value object or a different ownership | ContainerTest |
| `ZERO-4102` | active | Ambiguous implementation | Several beans match an injection point without a unique `@Priority` or `@Name` | Disambiguate the injection | ContainerTest |
| `ZERO-4103` | active | Inaccessible or invalid component constructor | A component has no usable constructor, injects a missing bean, declares an invalid injection point, or carries an invalid `@Scheduled` declaration (both or neither timing source, an unregistered key, a non-positive resolved period, or a provider that throws) | Fix the component or schedule declaration, and register the provider through `ZeroBuilder.scheduleTicks` | ContainerTest, ScheduledTasksTest, ZeroSchedulingKeyTest |
| `ZERO-4104` | active | Invalid player cache field | A `@PlayerCache` field is not `Map<UUID, ?>`, `Set<UUID>` or `Map<?, UUID>`, is null, is static, is also `@Autowired`, or cannot be purged | Declare an initialized mutable collection with a UUID key, element or value | PlayerCacheRegistryTest |
| `ZERO-4105` | active | Player cache cleanup failed | An `AutoCloseable` value or key removed from a `@PlayerCache` collection threw while closing | Inspect the logged cause; the entry was already removed and the remaining entries continue | PlayerCacheRegistryTest |
| `ZERO-4201` | active | Invalid signal dependency | A computed value or effect depends on itself, on a descendant or sibling scope, or on a signal implementation outside the library | Read the signal through `Ref.watch` and keep the dependency in the same scope or an ancestor scope | SignalScopeTest, SignalCompositionTest |
| `ZERO-4202` | active | Signal graph accessed off the global thread | A write, computed read, effect or scope operation runs outside the server global thread | Run it on the server thread, or read a state signal as a snapshot | SignalThreadingTest |
| `ZERO-4203` | active | Signal, effect or scope used after disposal | A signal, effect or scope is used after its scope was closed | Keep the scope alive for as long as its nodes are read, or create a new scope | SignalScopeTest, SignalCoreTest |
| `ZERO-4204` | active | Signal operation is not allowed here | A computed value writes a signal, a node is created or a scope is closed during an evaluation, a batch is open at close, or a `Ref` is used after its evaluation | Move the operation outside the evaluation or batch and use `Ref.onDispose` for cleanup | SignalScopeTest, SignalEffectTest |
| `ZERO-4205` | active | Signal effect or cleanup failed | An effect body or a cleanup action threw | Inspect the logged cause; a first-run failure fails the caller, later runs are reported and the effect stays subscribed | SignalEffectTest |
| `ZERO-4206` | active | Signal update did not settle | Effects kept invalidating signals after 100 dispatch rounds | Break the write loop; read with `peek()` when the value must not create a dependency | SignalEffectTest |
| `ZERO-4207` | active | Signal scope disposal failed | A cleanup action failed while a scope was closing | Inspect the logged cause; the remaining cleanups already ran | ZeroSignalIntegrationTest |
| `ZERO-5001` | active | Lifecycle operation called off the main thread | `close()`, `reload()`, the first `ui()`/`dataStore()` call, an undiscovered `zero.config(T)` binding or a `ZeroListener#register()` call runs outside the global thread | Move initialization, reload, shutdown and listener registration to the server global thread | ZeroReloadAndCacheTest, ProgressiveAdoptionTest, ZeroTemporaryListenerTest |
| `ZERO-5002` | active | Service used after close | A container, scheduler, UI, data or temporary-listener call runs after `close()`, or a closeable service is first created while `close()` is running | Keep a live instance or re-create it; initialise closeable services before shutdown | ContainerTest, ProgressiveAdoptionTest, ZeroTemporaryListenerTest |
| `ZERO-5003` | planned | Unsupported Paper version | The server is outside the supported baseline | Run Paper 26.3 or a Folia build exposing the same Paper API, with Java 25 | planned (version probe) |
| `ZERO-5004` | active | Message catalog missing or invalid | A catalog is absent, empty, invalid or cannot be rendered | Check the data folder, YAML, locale, key and MiniMessage template | AdventureTextBackendTest |
| `ZERO-5005` | active | Selection accessed off the global thread | A live selection, a handle or a handle property is evaluated outside the server global thread | Evaluate it on the server thread, or take a snapshot on that thread and use the snapshot elsewhere | SelectionThreadingTest |
| `ZERO-5006` | active | Execution scheduling or callback failed | A region executor resolves a world that is no longer loaded, or an execution supplier/callback throws | Check the world and target lifetime, or inspect the logged cause from the callback | BukkitExecutionServiceTest |
