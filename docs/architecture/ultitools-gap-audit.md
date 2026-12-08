# UltiTools API and developer-experience gap audit

Status: active. Baseline: `0.3.0`. Owner: architecture owner. Review: every minor release and when
the UltiTools comparison baseline moves.

This page records the comparison that drives the `0.3.0` developer-experience closure. It is a
decision record, not a second compatibility contract: behaviour promises live in
[`../../COMPATIBILITY.md`](../../COMPATIBILITY.md), and migration mappings live in
[`../migration/ultitools.md`](../migration/ultitools.md).

## 1. Scope and method

Comparison baseline: the local `UltiTools-Reborn` tree (7.2.0 release, 7.3.0-SNAPSHOT architecture
documents) and its `FEATURES.md`, `CONVENIENCE-API.md` and `DECLARATIVE-API.md`.

Only the Zero product boundary is compared: the daily 20% of commands, configuration, text, items,
data, UI, scheduling, events, lifecycle and diagnostics. UltiTools' module loader, UltiCloud, panel,
management commands, AOP proxies, economy/mail/teleport services and its test kit are outside the
comparison because they are explicit non-goals or need a separate artifact. A capability is a Zero
gap only when all three are true:

1. it is useful to a plain Paper plugin, not only to a framework host;
2. it can be added without a runtime dependency, a new module or a new top-level type; and
3. its absence either contradicts a documented promise or leaves a routine task without a safe API.

## 2. Findings

Legend: **closed** means the same baseline now has a tested API; **partial** means the useful core
exists but the UltiTools syntax or a less common policy does not; **deferred** means the gap is real
but does not belong in this batch; **non-goal** means Zero deliberately does not mirror it.

| Area | UltiTools | Zero before this change | Decision |
| --- | --- | --- | --- |
| Command sender policy | `@CmdTarget(PLAYER/CONSOLE/BOTH)` | only explicit `@Sender`; no console-only route; quick start claimed `Player` parameters were inferred | closed: infer any `CommandSender` subtype, including `ConsoleCommandSender`; `@Arg` still wins |
| Command help | custom `handleHelp` | generated help, but an explicit `help` route was swallowed; restricted routes were listed | closed: explicit help wins, help/completion filter permission, OP and sender type |
| Command runtime errors | unified reply and log | synchronous body failures reached the sender but were not logged | closed: `ZERO-1106` log plus `command.error` receipt on both sync and async paths |
| Command completion | `@CmdSuggest` method/class scanning | named `ZeroBuilder.suggestion` providers and built-ins | partial: the explicit provider is the supported equivalent; annotation scanning is not mirrored |
| Command concurrency | `@UsageLimit` sender/all lock | none | deferred; needs a concurrency policy and lock lifecycle of its own |
| Config field errors | field-level reasons | first error aborts binding | closed: all field conversion/constraint errors are aggregated with `file:path` locations |
| Config collections | typed converters | only `List<String>` documented; `List<UUID>` was accepted but broken | closed for `List<T>`/`Set<T>` of supported scalar types; custom converters remain deferred |
| Config numeric constraints | range checks | `@Range` used `longValue()`, so decimal bounds were truncated | closed: decimal fields compare as `double`; non-finite values are rejected |
| Text values | `Text.of(key, args)` | literal, parsed or key only | closed: `Text.of`, `Text.parsed(template, args)`, embedded arguments and explicit-locale render |
| Data transaction | multi-table transaction | opening a new table through `zero.data(...)` inside the callback failed | closed: new tables join the transaction snapshot |
| Data query surface | `first`, `exists`, `orderByDesc` | `query/count/page` only | closed for single-result and existence helpers; `like`, `limit/offset` remain deferred |
| UI session | menu close hook | no close callback; consumers had to listen for inventory events themselves | closed: `Menu.onClose`, once per session, not fired by in-place update |
| Item derivation | builder from an existing value | immutable but no copy builder | closed: `ItemSpec.toBuilder` |
| Lifecycle | framework-managed plugin lifecycle | `ZeroPlugin` could leak a running instance when a callback threw | closed: both lifecycle callbacks are failure-safe |
| Builder validation | duplicate declarations rejected | duplicate argument/suggestion registrations silently overwrote | closed: duplicate registrations throw at configuration time |
| Test kit | `ultitools-testkit` | none | deferred; a consumer test artifact is a separate distribution decision |
| Additional data backends | SQLite/MySQL | JSON only, locked table files | non-goal in this batch; JDBC stays a v1.1 decision |
| Declarative/Grid UI | experimental Grid/declarative layer | Menu/dialog primitives only | non-goal; the seed design keeps Grid out of the v1 core |
| Player cache | `@PlayerCache` | none | deferred; a plain `Map` plus a quit listener remains the documented v1 recipe |
| Config-bound cooldowns/schedules | `@CmdCD(key)`, config-bound `@Scheduled` | literal values only | deferred; it crosses config, command and runtime ownership |
| Custom config converters | converter registry | fixed value-type table | deferred; it would add a public SPI and a new declaration surface |
| Brigadier backend | command engine | `CommandMap` registration | deferred to a command-runtime decision (seed design `Q-12`) |

## 3. What changed in this batch

The closure deliberately uses only existing top-level Zero types. It does not change the four
layers, the eight slices, the module graph, the published artifact, the platform-type allowlist or
the error-code catalog.

- Command sender inference and console-only routes; help and completion visibility; synchronous
  error logging.
- Deferred `Text` arguments and explicit-locale rendering, preserved through item snapshots.
- Aggregated configuration errors, typed `List`/`Set` values and decimal `@Range`.
- Transactions that lazily open tables; `findFirst`, `exists(Query)` and `orderByDesc`.
- Menu close callbacks with once-only, session-scoped delivery.
- Failure-safe `ZeroPlugin` callbacks and duplicate-registration errors in `ZeroBuilder`.
- `ItemSpec.toBuilder`.

The implementation is covered by `CommandCompilerTest`, `PaperCommandInstallerTest`,
`MessagesTest`, `ItemsTest`, `YamlConfigBinderTest`, `DataStoreTest`, `PaperUiBackendTest`,
`UiIntegrationTest`, `ZeroIntegrationTest` and `ZeroPluginLifecycleTest`.

## 4. What remains deliberately absent

| Capability | Why it is not in this batch | Where it is documented |
| --- | --- | --- |
| JDBC/MySQL backend | a new adapter with connection pooling would break the zero-dependency promise and the v1 data budget | [`../../COMPATIBILITY.md`](../../COMPATIBILITY.md) §6, ADR-0007 |
| Grid/declarative/reactive GUI | a second UI model with its own lifecycle; the seed keeps it experimental and out of v1 | [`../ultikits-zero-design.md`](../ultikits-zero-design.md) §5.9 |
| `@PlayerCache` | a domain cache with eviction/expiry policy; the listener recipe is enough for v1 | [`../cookbook.md`](../cookbook.md) |
| Test kit | a separate artifact and distribution channel, not a method on the library | [`../../COMPATIBILITY.md`](../../COMPATIBILITY.md) §9 |
| `@UsageLimit` | concurrency locks need acquisition/release, re-entry and shutdown policy; no core consumer needs them yet | this page |
| Config-bound cooldowns and schedules | crosses config, command and runtime ownership; the literal forms stay stable | [`../ultikits-zero-design.md`](../ultikits-zero-design.md) §5.10 |
| Custom config converters | a public SPI and a new declaration surface; the fixed table covers the daily scalar types | this page |
| Brigadier backend | the `CommandMap` backend is the v1 contract; a second backend needs a registration comparison | [`../ultikits-zero-design.md`](../ultikits-zero-design.md) §9 `Q-12` |
| Module loader, cloud, panel, AOP, economy/mail/teleport | outside the library boundary | [`../../COMPATIBILITY.md`](../../COMPATIBILITY.md) §9 |

## 5. Version note

The repository now releases this batch as `0.3.0`. New methods are marked `@since 0.3.0`; the `0.2.0`
release notes remain the historical record of the preceding surface.
