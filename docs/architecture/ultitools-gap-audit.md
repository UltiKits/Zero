# UltiTools API and developer-experience gap audit

Status: active. Baseline: `0.9.0`. Owner: architecture owner. Review: every minor release and when
the UltiTools comparison baseline moves.

This comparison began in `0.3.0` and `0.4.0`. Later changes are listed by version below.
Behavior promises live in
[`../../COMPATIBILITY.md`](../../COMPATIBILITY.md), and migration mappings live in
[`../migration/ultitools.md`](../migration/ultitools.md).

## 1. Scope and method

Comparison baseline: the local `UltiTools-Reborn` tree (7.x release and 7.3.0-SNAPSHOT architecture
documents) and its `FEATURES.md`. The `0.4.0` pass also re-read the command, configuration, item,
UI, data, scheduling and utility packages rather than only the feature index.

Only the Zero product boundary is compared: commands, configuration, text, items,
data, UI, scheduling, events, lifecycle and diagnostics. UltiTools' module loader, UltiCloud, panel,
management commands, AOP proxies, economy/mail/teleport services and its test kit are outside the
comparison because they are explicit non-goals or need a separate artifact. A capability is a Zero
gap only when all three are true:

1. it is useful to a plain Paper plugin, not only to a framework host;
2. it can be added without a runtime dependency, a new module or a new top-level root type; and
3. its absence either contradicts a documented promise or leaves a routine task without a safe API.

## 2. Findings

Legend: **closed** means the same baseline now has a tested API; **partial** means the useful core
exists but the UltiTools syntax or a less common policy does not; **deferred** means the gap is real
but does not belong in this batch; **non-goal** means Zero deliberately does not mirror it.

| Area | UltiTools | Zero before `0.4.0` | Decision |
| --- | --- | --- | --- |
| Command concurrency | `@UsageLimit(SENDER/ALL)` | none | closed: `@UsageLimit` refuses a concurrent invocation non-blockingly; the lock releases on return, throw or async completion |
| Config-bound cooldown | `@CmdCD(config, key)` | literal seconds only | closed: `@Cooldown(key)` plus `ZeroBuilder.cooldown(String, IntSupplier)`; resolved per invocation |
| Custom config converters | `@ConfigConverterFor` | fixed value table | closed: `ConfigConverter<T>` and `ZeroBuilder.converter(...)`, including collection elements |
| Config write-back | `ConfigEntity.save()` | none | closed: `ConfigModel.save()` validates first, writes in place and preserves comments/unknown keys |
| Config Bukkit types | `ConfigurationSerializable`, `World` | String/boolean/number/UUID/Duration/enum only | closed for `Material`, `NamespacedKey` and `World`; arbitrary `ConfigurationSerializable` stays a converter job |
| Query window and `like` | `limit/offset`, `LikeType` | none | closed: `Query.limit/offset`, `Op.LIKE` with `%`/`_`, defined count/page/delete composition |
| Menu pagination | none (manual rebuild) | cookbook recipe with an unchecked page index | closed: `PagedMenu` with clamped pages, automatic navigation and in-place updates |
| Click refresh | manual `update` in a click action | the backend closed the menu first, so `update` reopened it | closed: `Button.refresh` keeps the session open; `Menu.Builder.fill` provides inert borders |
| Form cancellation | dialog close reason | `Form` had no cancel callback | closed: `Form.Builder.onCancel`; a blank required field still re-prompts |
| UI session introspection | session API | none | closed: `UiService.isOpen/current` |
| Player cache | `@PlayerCache` | none | closed for `Map<UUID, ?>`, `Set<UUID>` and `Map<?, UUID>`; `saveBeforeRemove` stays out because persistence belongs to the data slice |
| Global reload | `UltiToolsAPI.reload` + `ReloadReport` | per-model `reload()` and `messages().reload()` only | closed: `Zero.reload()` returns `ReloadReport` and aggregates per-model failures |
| Scheduler API symmetry | `TaskHandle` for scheduled work | `sync` returned `void` while its siblings returned handles | closed: `sync` returns `TaskHandle` |
| Paper/Folia execution-context symmetry | Folia callers branch between the global, region, entity and async schedulers | `Scheduler` exposed only global and async affinity | closed: `zero.executors()` provides explicit `global()`, `async()`, `region(...)` and `entity(...)` contexts, and `Execution` chains return to the owning context without hiding region ownership |
| Player, entity and chunk selection | `Players`/`Entities`/`Chunks`, live/snapshot/single selections, UUID handles | none | closed in `0.6.0`: `zero.selection()` returns live selections with deterministic order, freezes snapshots and resolves UUID handles; an off-thread evaluation is `ZERO-5005` |
| Command sender policy | `@CmdTarget(PLAYER/CONSOLE/BOTH)` | sender parameter types | already closed in `0.3.0` |
| Command help | custom `handleHelp` | generated help | already closed in `0.3.0` |
| Command runtime errors | unified reply and log | sender receipt only | already closed in `0.3.0` |
| Command completion | `@CmdSuggest` scanning | named provider keys | partial: the explicit provider is the supported equivalent; annotation scanning is not mirrored |
| Config field errors/collections | field-level reasons | first error aborted binding | already closed in `0.3.0`; decimal `@Range` and `List`/`Set` are covered |
| Text values/locales | `Text.of(key, args)`, per-player locale | literal, parsed or key only | already closed in `0.3.0`; `0.4.0` adds catalog-path overloads |
| Data transactions | multi-table transaction | a new table inside the callback failed | already closed in `0.3.0` |
| Item derivation | builder from a value | no copy builder | already closed in `0.3.0`; `0.4.0` adds `addLore` |
| Lifecycle safety | framework-managed lifecycle | a throwing callback could leak a running instance | already closed in `0.3.0` |
| Builder validation | duplicate declarations rejected | duplicate registrations overwrote | already closed in `0.3.0`; `0.4.0` extends it to cooldown keys and converters |
| Test kit | `ultitools-testkit` | none | deferred; a consumer test artifact is a separate distribution decision |
| Config-bound schedules | `@Scheduled(periodKey/delayKey)` + `TaskManager` in-place reschedule | literal ticks only | closed: `@Scheduled(periodKey/delayKey)` plus `ZeroBuilder.scheduleTicks(key, zero -> ...)`; `Zero.reload()` re-resolves and restarts key-bound tasks with a fresh phase, keeps the previous schedule on a provider failure and reports it |
| Titles and subtitles | `NotificationService.sendTitleNotification` | action bar only | closed: `Messages.sendTitle(...)` renders both parts per recipient with default or explicit fade times |
| Catalog introspection | `Messages#isDefined` | only `sendOrDefault` at the call site | closed: `Messages.has(key)` / `has(path)` |
| Change notification | `ConfigChangeListener#onConfigReload` | none | closed: `ConfigModel.onReload()` runs after every successful reload |
| Temporary listeners | `TempListener.common(...)`, filter/priority builder and a static registration set | none: a component `Listener` is registered only at activation | closed: `zero.listener(EventClass)` builds a scoped listener with filter, priority, `ignoreCancelled`, `expiresAfter(Ticks)` and a handler that returns `true` to remove it; the owning instance removes the rest at close |
| Arbitrary item components | `ItemSpec.Builder#data(Valued/NonValued)` | seven controlled components only | closed: `ItemSpec.Builder.data(...)` applies any component; it stays out of the JSON snapshot, which the Javadoc and `COMPATIBILITY.md` state |
| GUI placement helpers | `SlotUtils`, grid widgets | raw slot index only | partially closed: `Menu.Builder.button(row, column, ...)` and `fillBorder(...)`; the declarative layer stays a non-goal |
| Transaction result | `DataOperator#transaction(Callable<R>)` | `Consumer` only | closed: `DataStore.transactionReturning(Function)` (a separate method, because an overload would be ambiguous) |
| Form initial value | `SliderInput`/`ToggleInput` initial values | no text initial | closed: `Form.TextField.initial` and `Form.Builder.text(..., initial)` |
| Additional data backends | SQLite/MySQL | JSON only | non-goal in this batch; a JDBC adapter would require a separate decision |
| Declarative/Grid UI | experimental Grid/declarative layer | Menu/dialog primitives + `PagedMenu` | non-goal; the seed design keeps Grid out of the v1 core |
| AOP transactions, `@ExceptionCatch`, conditional beans, `BeanProvider` | proxies and agents | explicit transactions and constructor injection | non-goal; no agent or bytecode rewriting |
| Brigadier backend | command engine | `CommandMap` registration | deferred to a command-runtime decision (seed design `Q-12`) |
| Economy/mail/teleport/notifications | domain services | cookbook recipes | non-goal; domain services are not part of the library |

## 3. Changes by release

| Version | Decisions following the comparison | Representative tests in this checkout |
| --- | --- | --- |
| [0.3.0](../releases/0.3.0.md) | Inferred command senders, structured text arguments, full field errors, multi-table transactions and menu close callbacks | `CommandCompilerTest`, `MessagesTest`, `DataStoreTest`, `BukkitUiBackendTest` |
| [0.4.0](../releases/0.4.0.md) | Concurrency limits, converter registration, configuration writes, query windows, menu pagination, title rendering, cache cleanup and provider-bound schedules | `QueryOpTest`, `PlayerCacheRegistryTest`, `YamlConfigBinderTest`, `ZeroSchedulingKeyTest` |
| [0.5.0](../releases/0.5.0.md) | Explicit platform composition and three distribution choices | `DependencyPolicyTest`, `PublishArtifactIT` |
| [0.6.0](../releases/0.6.0.md) | Platform interfaces, automatic package discovery and the instance-based selection API | `ZeroSelectionTest`, `SelectionThreadingTest` |
| [0.7.0](../releases/0.7.0.md) | Scoped signals, initial configuration hook and closeable cache values | `SignalShopScenarioTest`, `ZeroConfigReloadHookTest`, `PlayerCacheRegistryTest` |
| [0.8.0](../releases/0.8.0.md) | Explicit declarations, plain JavaPlugin entry and lazy services | `ProgressiveAdoptionTest` |
| 0.9.0 (unreleased) | UltiTools temporary listeners with instance-owned cleanup, a deadline and the `ListenerRegistrar` port; explicit Paper/Folia execution contexts and result chains | `TemporaryListenersTest`, `BukkitListenerRegistrarTest`, `ZeroTemporaryListenerTest`, `ExecutionImplTest`, `BukkitExecutionServiceTest` |

The [drift audit](current-tree.md#5-drift-audit-2026-12-09) records structural differences.
Use the [API reference](../../website/content/docs/en/api-reference/index.mdx) for current signatures.

## 4. What remains deliberately absent

| Capability | Reason | Where it is documented |
| --- | --- | --- |
| JDBC/MySQL backend | a new adapter with connection pooling would break the zero-dependency promise and the v1 data budget | [`../../COMPATIBILITY.md`](../../COMPATIBILITY.md) §6, ADR-0007 |
| Dedicated declarative grid UI | a second UI model with its own lifecycle; `PagedMenu` covers the common list case | [`../ultikits-zero-design.md`](../ultikits-zero-design.md) §5.9 |
| Test kit | a separate artifact and distribution channel, not a method on the library | [`../../COMPATIBILITY.md`](../../COMPATIBILITY.md) §9 |
| `saveBeforeRemove` for `@PlayerCache` | persistence belongs to the data slice; a cache is memory-only by contract | [`../../COMPATIBILITY.md`](../../COMPATIBILITY.md) §2.4 |
| Command validator/AOP chain, `@ExceptionCatch` | an interceptor layer would add an agent or a proxy contract; typed failures remain explicit | this page |
| `@CmdSuggest` annotation scanning | the named provider covers the same use without scanning consumer methods | [`../migration/ultitools.md`](../migration/ultitools.md) |
| Brigadier backend | the `CommandMap` backend is the v1 contract; a second backend needs a registration comparison | [`../ultikits-zero-design.md`](../ultikits-zero-design.md) §9 `Q-12` |
| Module loader, cloud, panel, AOP, economy/mail/teleport | outside the library boundary | [`../../COMPATIBILITY.md`](../../COMPATIBILITY.md) §9 |
