# Error codes

Status: active. Baseline: `0.5.0` (M8). Owner: diagnostics owner. Review: every new code and
every release.

Every diagnostic carries a stable `ZERO-NNNN` code. Declaration errors are aggregated and reported
before activation; runtime errors log with context and return a short message to the command sender.
A code becomes `active` when the slice that emits it lands with its trigger test; `planned` codes are
documented but not yet emitted.

## Format and logging

- Log line: `[UltiKits Zero] <ZERO-CODE> <message>`.
- Use the injected `Logger`; never `Bukkit.getLogger()`, `System.out` or `printStackTrace()`.
- Do not log passwords, tokens, chat content, full paths or IP addresses.
- Each active code has a summary, a trigger, a fix, and at least one test that triggers it.
- A code literal found in `src/main/java` must appear in this catalog; the build fails otherwise.

## Segments

| Segment | Range | Meaning |
| --- | --- | --- |
| `ZERO-1xxx` | declaration and registration | duplicate routes, unknown argument types, sender/target mismatch, late registration |
| `ZERO-2xxx` | configuration | duplicate key spellings, validation failures, unwritable files |
| `ZERO-3xxx` | data | illegal table names, corrupt files, atomic-write failures, transaction timeouts |
| `ZERO-4xxx` | container | circular dependencies, ambiguous implementations, inaccessible constructors |
| `ZERO-5xxx` | lifecycle and environment | off-thread close, use after close, unsupported Paper version, missing catalog |

## Catalog

| Code | Status | Summary | Trigger | Fix | Test |
| --- | --- | --- | --- | --- | --- |
| `ZERO-1100` | active | Declaration validation failed | One or more declaration errors were aggregated before activation | Fix the reported declarations and restart | ErrorCodeTest |
| `ZERO-1101` | active | Duplicate command route | Two subcommands compile to the same path | Rename or remove one route | CommandCompilerTest |
| `ZERO-1102` | active | Non-public subcommand | A command method is not public | Make the method public | CommandCompilerTest |
| `ZERO-1103` | active | Argument cannot be parsed | Input does not match the declared argument type | Correct the value or the usage | CommandCompilerTest |
| `ZERO-1104` | active | Sender or target mismatch | Console runs a player-only command, or the target does not exist | Use the correct sender or target | ZeroIntegrationTest, BukkitCommandInstallerTest |
| `ZERO-1105` | active | Permission denied | The sender lacks the route permission or is not an operator | Grant the permission or use an allowed sender | ZeroIntegrationTest |
| `ZERO-1106` | active | Command execution failed | A command method threw an exception | Inspect the logged cause and fix the method | ZeroIntegrationTest, BukkitCommandInstallerTest |
| `ZERO-1201` | active | Command registered after activation | A command is added after the activation window | Declare it before `enable()` and restart | BukkitCommandInstallerTest |
| `ZERO-2101` | active | Duplicate configuration key | The same path exists as both a nested and a flat key | Keep one spelling and remove the other | YamlConfigBinderTest |
| `ZERO-2102` | active | Configuration validation failed | A field violates a range, pattern, size or nullability constraint, or the file cannot be parsed | Fix the value or the constraint | YamlConfigBinderTest, ZeroIntegrationTest |
| `ZERO-2103` | active | Configuration file not writable | The file or directory denies writes, including a failed `ConfigModel.save()` | Fix permissions or the path | YamlConfigBinderTest |
| `ZERO-3101` | active | Illegal table name | A table name is empty or contains characters outside `[a-z0-9_]` | Rename the table | DataStoreTest |
| `ZERO-3102` | active | Data file is corrupt | JSON parsing fails at startup | Restore the renamed `.corrupt-*` file | DataStoreTest |
| `ZERO-3103` | active | Atomic write failed | The temporary file cannot be written or renamed | Check disk space and permissions | DataStoreTest |
| `ZERO-3105` | active | Entity declaration is invalid | An entity lacks `@Table`, uses an unsupported column type or declares duplicate columns | Fix the entity class | DataStoreTest |
| `ZERO-3106` | active | Data store is already in use | A second store opened the same data directory | Close the other instance or use a different `data(...)` directory | DataStoreTest |
| `ZERO-3104` | active | Data write timed out | A flush exceeded the configured timeout | Raise the timeout or reduce the write batch | DataStoreTest |
| `ZERO-4101` | active | Circular dependency | The container found a constructor or field cycle | Break the cycle with a value object or a different ownership | ContainerTest |
| `ZERO-4102` | active | Ambiguous implementation | Several beans match an injection point without a unique `@Priority` or `@Name` | Disambiguate the injection | ContainerTest |
| `ZERO-4103` | active | Inaccessible or invalid component constructor | A component has no usable constructor, injects a missing bean, declares an invalid injection point, or carries an invalid `@Scheduled` declaration (both or neither timing source, an unregistered key, a non-positive resolved period, or a provider that throws) | Fix the component or schedule declaration, and register the provider through `ZeroBuilder.scheduleTicks` | ContainerTest, ScheduledTasksTest, ZeroSchedulingKeyTest |
| `ZERO-4104` | active | Invalid player cache field | A `@PlayerCache` field is not `Map<UUID, ?>`, `Set<UUID>` or `Map<?, UUID>`, is null, is static, is also `@Autowired`, or cannot be purged | Declare an initialized mutable collection with a UUID key, element or value | PlayerCacheRegistryTest |
| `ZERO-5001` | active | Lifecycle operation called off the main thread | `close()` or `reload()` runs outside the global thread | Call it from `onDisable` or the server thread | ZeroReloadAndCacheTest |
| `ZERO-5002` | active | Service used after close | A container, scheduler, UI or data call runs after `close()` | Keep a live instance or re-create it | ContainerTest |
| `ZERO-5003` | planned | Unsupported Paper version | The server is outside the supported baseline | Run Paper 26.3 or a Folia build exposing the same Paper API, with Java 25 | planned (version probe) |
| `ZERO-5004` | active | Message catalog missing or invalid | A configured catalog directory or file cannot be loaded | Add the catalog or fix the path | AdventureTextBackendTest |
