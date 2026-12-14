# Rule inventory and checker status

Status: living document. Baseline: `0.9.0` (temporary listeners and execution contexts). Owner: architecture owner. Review: every
rule change and every release.

The table distinguishes checks that run automatically from expectations that still need review.
The budget is 27 rules under [ADR-0012](../adr/0012-rule-inventory-and-package-map.md) and
[ADR-0014](../adr/0014-platform-spi-and-explicit-injection.md). Add the decision, owner and checker
together. Every automated failure blocks the build. Exceptions require an accepted decision and an
[expiring debt entry](debt.md).

## 1. Rule status

**Implemented** means a check enforces the stated scope. **Partial** identifies what still depends
on review, an optional environment or a missing test. **Deferred** means there is no checker yet.

| ID | Rule | Mechanism | Gate | Status | Owner |
| --- | --- | --- | --- | --- | --- |
| `ARCH-Z01` | `kernel` imports no `org.bukkit` / `io.papermc` / `com.mojang` / `net.minecraft`, calls no `Bukkit.*` | module classpath + ArchUnit | `ArchitectureTest#kernelIsPlatformFree` | implemented | architecture owner |
| `ARCH-Z02` | Both `bootstrap` and platform implementations depend on contracts in `api` and `kernel`. `data`/`bukkit`/`paper`/`folia` are the platform layer | module graph + ArchUnit `LayeredArchitecture` | `DependencyPolicyTest`, `ArchitectureTest#layersRespectDependencyDirection` | implemented; `bootstrap` never depends on an implementation module (`ARCH-Z22`) | architecture owner |
| `ARCH-Z03` | Cross-slice imports go through contract packages; no `.internal` leakage | ArchUnit | `ArchitectureTest#internalPackagesDoNotLeakAcrossSlices` | implemented; the composition root and the three platform entry packages are exempt (ADR-0006, ADR-0014) | architecture owner |
| `ARCH-Z04` | Slices are free of cycles | ArchUnit `SlicesRuleDefinition` | `ArchitectureTest#slicesAreFreeOfCycles` | implemented | architecture owner |
| `ARCH-Z05` | `Bukkit.*` only in `platform` (incl. `bukkit`/`paper`/`folia`) and `bootstrap` | ArchUnit | `ArchitectureTest#bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap` | implemented | platform owner |
| `ARCH-Z06` | No static mutable registries; `ThreadLocal` cleaned or absent | source scan + two-instance tests | `SourceRulesTest`, `BukkitUiBackendTest` | partial: `ThreadLocal` and static mutable fields are scanned; UI double-instance dispatch is covered, the full classloader/unload test remains open | runtime owner |
| `ARCH-Z07` | Every public type has an API-index entry, status, `@since`, javadoc; public platform types only in the three entry packages | generated API index + Javadoc scan | `ApiIndexTest` | implemented; the committed `compatibility/api-index.json` must match the sources | API owner |
| `ARCH-Z08` | `.internal` types never appear in stable/provisional signatures | bytecode/signature scan | none yet | deferred; `PlatformTypeAllowlistTest` covers external platform types, not internal leakage | API owner |
| `ARCH-Z09` | Platform types stay inside the controlled list; no CraftBukkit/NMS reflection | ArchUnit + signature scan + source scan | `ArchitectureTest`, `SourceRulesTest`, `PlatformTypeAllowlistTest` | implemented: kernel purity, `data` purity, the public-signature allowlist and `setAccessible` (container, platform adapters) are executable; ADR-0017 adds `EntityType` and `Chunk` for the selection API; ADR-0020 adds `Event` and `EventPriority` for temporary listeners | platform owner |
| `ARCH-Z10` | No project package-name literals, relative resource paths or `ServiceLoader`; resources use absolute paths | source scan + relocation IT | `SourceRulesTest`, `RelocationIT` | implemented: the JAR contains only `com/ultikits/zero` classes, the relocation profile loads a relocated JAR, and the only runtime probe is the Folia server class in `PaperPlatforms` (ADR-0014/ADR-0022) | architecture owner |
| `ARCH-Z11` | Every published POM has no dependencies; only Paper/Adventure appear as `provided`; one self-contained artifact; no agent | Enforcer + POM/JAR tests | `pom.xml`, `DependencyPolicyTest`, `PublishArtifactIT` | implemented | release owner |
| `ARCH-Z12` | Banned package names; every contract package has `package-info.java` | source scan + policy test | `SourceRulesTest`, `RepositoryPolicyTest` | implemented | architecture owner |
| `ARCH-Z13` | File ≤ 600 lines; public method budget ≤ 20/30 | source scan | `SourceRulesTest` | partial: file length is checked; the method budget remains deferred | architecture owner |
| `ARCH-Z14` | Every registration goes through the registration ledger | ledger + tests | `RegistrationLedgerTest`, `ZeroIntegrationTest`, `ZeroTemporaryListenerTest` | implemented for commands, component and temporary listeners, tasks and UI shutdown; the temporary-listener registry adds one aggregate entry | runtime owner |
| `ARCH-Z15` | `kernel` tests load no Paper; every slice has a server-free test; a composition-root and a Folia lane exist | module classpath + CI | `KernelLaneTest`, `CommandCompilerTest`, `AdventureTextBackendTest`, `TaskSchedulerTest`, `ItemsTest`, `DataStoreTest`, `YamlConfigBinderTest`, `BukkitUiBackendTest`, `FoliaRuntimeBackendTest`, `SelectionSemanticsTest`, `PlayersSelectionTest`, `SelectionThreadingTest`, `SignalCoreTest`, `SignalScopeTest`, `SignalCompositionTest`, `SignalAsyncTest`, `SignalShopScenarioTest`, `UiIntegrationTest`, `ZeroIntegrationTest`, `ZeroTemporaryListenerTest`, `TemporaryListenersTest`, `BukkitListenerRegistrarTest`, `ExecutionImplTest`, `BukkitExecutionServiceTest`, `ProgressiveAdoptionTest` | implemented: every slice has a module-local or MockBukkit lane; the kernel lane has no Paper; the bootstrap compile classpath excludes implementation modules | slice owners |
| `ARCH-Z16` | No runtime download, `System.exit`, global executor or external process | source scan | `SourceRulesTest` | implemented | architecture owner |
| `ARCH-Z17` | Command declarations are validated before registration; duplicate roots are rejected | compiler + tests | `CommandCompilerTest`, `ZeroIntegrationTest` | implemented | command owner |
| `ARCH-Z18` | Configuration validates before mutation; missing keys are written with comments and unknown keys survive | binder + tests | `YamlConfigBinderTest`, `ZeroIntegrationTest` | implemented | config owner |
| `ARCH-Z19` | Item markers and JSON snapshots preserve supported spec fields. Raw server components are excluded | item tests | `ItemsTest` | implemented | item owner |
| `ARCH-Z20` | Validate entity declarations, quarantine corrupt files and replace individual files atomically where supported | data tests | `DataStoreTest` | implemented | data owner |
| `ARCH-Z21` | UI clicks are cancelled, sessions are removed on quit and forms collect required fields | UI tests | `BukkitUiBackendTest`, `UiIntegrationTest` | implemented; dialog rendering is supplied by the platform presenter | ui owner |
| `ARCH-Z22` | `bootstrap` compile classpath contains no implementation module; the composition root imports no `data`/`bukkit`/`paper`/`folia` class | Enforcer + ArchUnit + POM policy | `ArchitectureTest#bootstrapDependsOnlyOnAbstractions`, `DependencyPolicyTest#bootstrapHasNoImplementationDependencies` | implemented; fixture `BootstrapPlatformFixture` proves it fires | entry owner |
| `GOV-Z01` | Structural changes have an ADR with resolvable references | review process + workflow | `.github/workflows/adr-check.yml` | partial. CI checks supplied `ADR-NNNN` references. Reviewers identify structural changes that omitted a reference | maintainer |
| `GOV-Z02` | API index, deprecation ledger, migration table and changelog stay consistent | consistency test | `DocumentationConsistencyTest` | partial. The test checks selected version, ADR and migration facts. Review the full ledger and changelog at release time | API owner |
| `GOV-Z03` | Error codes are unique, in a declared segment and catalogued | policy test | `RepositoryPolicyTest#errorCodeCatalogIsConsistent` | implemented | diagnostics owner |
| `GOV-Z04` | PR and release checklists and changelog stay in sync; release tags are signed | CI + release workflow | `.github/workflows/release.yml`, `docs/releases/` | partial. CI compares tags to the POM and requires release notes. The release profile signs Maven artifacts when configured. Tag signatures and checklist alignment require review | release owner |
| `GOV-Z05` | Verify releases and the main branch, including Javadoc and aggregate line coverage | CI + release workflow | `pom.xml`, `.github/workflows/ci.yml`, `.github/workflows/release.yml` | partial. The 70% line gate runs in the full build. CI skips the Paper or Folia server launch without the corresponding download URL | release owner |

## 2. Gate locations

| Gate | Test class | Phase |
| --- | --- | --- |
| Layers, slices, cycles, internal leaks, kernel purity, data purity, Bukkit access, root package, bootstrap abstraction | `ArchitectureTest` | `test` |
| Rule non-vacuity | `ArchitectureRuleSelfTest`, `SourceRulesSelfTest` | `test` |
| Forbidden APIs, package names, resource paths, static state, file length | `SourceRulesTest` | `test` |
| Contract packages, docs presence, ADR shape, error catalog, debt expiry | `RepositoryPolicyTest` | `test` |
| POM scopes and allowlists | `DependencyPolicyTest` | `test` |
| Kernel lane classpath | `KernelLaneTest` | `test` (kernel module) |
| Composition-root classpath (no implementation module) | `DependencyPolicyTest`, `ARCH-Z22` ArchUnit rule | `test` (validate + qa gate) |
| Platform ports, catalog rendering, Paper/Folia backend wiring | `AdventureTextBackendTest`, `TaskSchedulerTest`, `PaperPlatformTest`, `FoliaRuntimeBackendTest`, `FoliaPlatformTest` | `test` (paper module) |
| End-to-end activation, listeners, tasks, close | `ZeroIntegrationTest` (MockBukkit) | `test` (bootstrap) |
| Self-contained POM, third-party-free JAR, size budget, platform isolation | `PublishArtifactIT` (one per distribution) | `verify` (Failsafe) |
| Structure report | `StructureReportIT` | `verify` (Failsafe) |
| Aggregate coverage (all library modules summed) | `CoverageGateTest` reading each module report | `test` in `qa`, after upstream `verify` |

## 3. Zero baseline

This repository has no structural baseline file and never will. Any violation fails the build.
Exceptions exist only as an accepted ADR plus a row in [`debt.md`](debt.md) with an owner, a created
version, an expiry version and an exit condition. Expired rows fail `RepositoryPolicyTest`; an
exception never crosses a major version and never covers a whole package or slice.

## 4. Deferred work

1. `.internal` signature leakage (`ARCH-Z08`) still needs a bytecode/signature scan.
2. Public method budget enforcement (`ARCH-Z13` remainder).
3. Full classloader/unload double-instance test (`ARCH-Z06` remainder).
4. Real-server coverage for `plugin.yml` libraries and a `paper-plugin.yml` loader. The relocation
   test loads a relocated JAR. The server scripts copy two separate JARs, including a thin
   plugin with no library resolver. Follow the [demo instructions](../../examples/zero-demo/README.md)
   to package a local test plugin, and record actual server logs separately.
5. Japicmp report-only comparison for 0.x releases.
6. A real-client UI interaction test; the dialog presenter is fake-tested and the live path needs
   a manual check.
7. API status promotion review. `ARCH-Z07` records status. The
   [per-release review](current-tree.md#6-per-release-review) remains manual.

None of these may be marked implemented in a pull request description until its checker exists and
fails on a fixture.

## 5. Changing a rule

- **Add:** ADR + checker + green current tree in one PR. A new rule and a new exception may not enter
  together.
- **Remove:** ADR explaining why the rule is no longer needed; update this inventory and the PR
  checklist.
- **Relax:** treat as removing the old rule and adding a weaker one; ADR required. Do not edit a
  constant in a pull request.
- Rule numbers are never reused. A deleted number stays a hole so old discussions remain resolvable.

## 6. Current exception

The M0 `archRule.failOnEmptyShould=false` override and `DEBT-Z001` were removed in `0.2.0`; every
rule is proven non-vacuous by its self-test and the current tree passes without the override.
