# Rule inventory and checker status

Status: living document. Baseline: `0.4.0` (M8). Owner: architecture owner. Review: every
rule change and every release.

This page is the single source of truth for **which rules are executable today**. The design
document states the intended rule set; this page states what the build actually enforces, so a rule
that is still planned cannot be mistaken for a green check.

The rule budget is 26 (ADR-0012). Adding a rule requires an ADR, a checker, an owner and a green
current tree in the same pull request; there is no "rule plus baseline" path. Every rule below is
blocking: an exception exists only as an accepted ADR plus a debt row, and the row's expiry version is
its exit condition.

## 1. Rule status

Legend: **implemented** = a failing check exists and a fixture proves it fires; **partial** = part of
the rule is executable and the remainder is listed in §4; **deferred** = documented but not executable
yet.

| ID | Rule | Mechanism | Gate | Status | Owner |
| --- | --- | --- | --- | --- | --- |
| `ARCH-Z01` | `kernel` imports no `org.bukkit` / `io.papermc` / `com.mojang` / `net.minecraft`, calls no `Bukkit.*` | module classpath + ArchUnit | `ArchitectureTest#kernelIsPlatformFree` | implemented | architecture owner |
| `ARCH-Z02` | Layer direction `bootstrap → platform → game → kernel`; no reverse edge | module graph + ArchUnit `LayeredArchitecture` | `DependencyPolicyTest`, `ArchitectureTest#layersRespectDependencyDirection` | implemented | architecture owner |
| `ARCH-Z03` | Cross-slice imports go through contract packages; no `.internal` leakage | ArchUnit | `ArchitectureTest#internalPackagesDoNotLeakAcrossSlices` | implemented; `bootstrap` is exempt as the composition root (ADR-0006) | architecture owner |
| `ARCH-Z04` | Slices are free of cycles | ArchUnit `SlicesRuleDefinition` | `ArchitectureTest#slicesAreFreeOfCycles` | implemented | architecture owner |
| `ARCH-Z05` | `Bukkit.*` only in `platform` and `bootstrap` | ArchUnit | `ArchitectureTest#bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap` | implemented | platform owner |
| `ARCH-Z06` | No static mutable registries; `ThreadLocal` cleaned or absent | source scan + two-instance tests | `SourceRulesTest`, `PaperUiBackendTest` | partial: `ThreadLocal` and static mutable fields are scanned; UI double-instance dispatch is covered, the full classloader/unload test remains open | runtime owner |
| `ARCH-Z07` | Every public type has an API-index entry, status, `@since`, javadoc | generated API index + Javadoc scan | `ApiIndexTest` | implemented at 66/100 types; the committed `compatibility/api-index.json` must match the sources | API owner |
| `ARCH-Z08` | `.internal` types never appear in stable/provisional signatures | bytecode/signature scan | none yet | deferred; `PlatformTypeAllowlistTest` covers external platform types, not internal leakage | API owner |
| `ARCH-Z09` | Platform types stay inside the controlled list; no CraftBukkit/NMS reflection | ArchUnit + signature scan + source scan | `ArchitectureTest`, `SourceRulesTest`, `PlatformTypeAllowlistTest` | implemented: kernel purity, `platform.data` purity, the public-signature allowlist and `setAccessible` (container, platform adapters) are executable | platform owner |
| `ARCH-Z10` | No package-name literals, relative resource paths or `ServiceLoader`; resources use absolute paths | source scan + relocation IT | `SourceRulesTest`, `RelocationIT` | implemented: the JAR contains only `com/ultikits/zero` classes and the `relocation` profile loads a relocated JAR | architecture owner |
| `ARCH-Z11` | Published POM has no dependencies; only Paper/Adventure appear as `provided`; no agent | Enforcer + POM/JAR tests | `pom.xml`, `DependencyPolicyTest`, `PublishArtifactIT` | implemented | release owner |
| `ARCH-Z12` | Banned package names; every contract package has `package-info.java` | source scan + policy test | `SourceRulesTest`, `RepositoryPolicyTest` | implemented | architecture owner |
| `ARCH-Z13` | File ≤ 600 lines; public method budget ≤ 20/30 | source scan | `SourceRulesTest` | partial: file length is checked; the method budget remains deferred | architecture owner |
| `ARCH-Z14` | Every registration goes through the registration ledger | ledger + tests | `RegistrationLedgerTest`, `ZeroIntegrationTest` | implemented for commands, listeners, tasks and UI shutdown | runtime owner |
| `ARCH-Z15` | `kernel` tests load no Paper; every slice has a server-free test | module classpath + CI | `KernelLaneTest`, `CommandCompilerTest`, `PaperTextBackendTest`, `PaperSchedulerTest`, `ItemsTest`, `DataStoreTest`, `YamlConfigBinderTest`, `PaperUiBackendTest`, `UiIntegrationTest`, `ZeroIntegrationTest` | implemented: every implemented slice has a module-local or MockBukkit lane; the kernel lane has no Paper | slice owners |
| `ARCH-Z19` | Rich items keep a stable marker and a JSON snapshot; rendering is reversible | item tests | `ItemsTest` | implemented | item owner |
| `ARCH-Z20` | Data declarations are validated, corrupt files quarantined and writes atomic | data tests | `DataStoreTest` | implemented | data owner |
| `ARCH-Z21` | UI clicks are cancelled, sessions are removed on quit and forms collect required fields | UI tests | `PaperUiBackendTest`, `UiIntegrationTest` | implemented; forms use Paper dialogs | ui owner |
| `ARCH-Z17` | Command declarations are validated before registration; duplicate roots are rejected | compiler + tests | `CommandCompilerTest`, `ZeroIntegrationTest` | implemented | command owner |
| `ARCH-Z18` | Configuration validates before mutation; missing keys are written with comments and unknown keys survive | binder + tests | `YamlConfigBinderTest`, `ZeroIntegrationTest` | implemented | config owner |
| `GOV-Z05` | Release, Javadoc and coverage gates run on every tag and on `main` | CI + release workflow | `pom.xml`, `.github/workflows/release.yml` | partial: Javadoc and the 70% coverage threshold run; the real-server gate remains local/manual | release owner |
| `ARCH-Z16` | No runtime download, `System.exit`, global executor or external process | source scan | `SourceRulesTest` | implemented | architecture owner |
| `GOV-Z01` | Structural changes have an ADR with resolvable references | review process + workflow | `.github/workflows/adr-check.yml` | implemented: the workflow resolves `ADR-NNNN` references in the PR body | maintainer |
| `GOV-Z02` | API index, deprecation ledger, migration table and changelog stay consistent | consistency test | `DocumentationConsistencyTest` | implemented for the version/ADR/migration facts; the full deprecation-ledger check remains a release review step | API owner |
| `GOV-Z03` | Error codes are unique, in a declared segment and catalogued | policy test | `RepositoryPolicyTest#errorCodeCatalogIsConsistent` | implemented | diagnostics owner |
| `GOV-Z04` | PR and release checklists and changelog stay in sync; release tags are signed | CI + release workflow | `.github/workflows/release.yml`, `docs/releases/` | implemented: the release workflow is version-agnostic and signs through the `release` profile when secrets are present | release owner |

## 2. Gate locations

| Gate | Test class | Phase |
| --- | --- | --- |
| Layers, slices, cycles, internal leaks, kernel purity, Bukkit access, root package | `ArchitectureTest` | `test` |
| Rule non-vacuity | `ArchitectureRuleSelfTest`, `SourceRulesSelfTest` | `test` |
| Forbidden APIs, package names, resource paths, static state, file length | `SourceRulesTest` | `test` |
| Contract packages, docs presence, ADR shape, error catalog, debt expiry | `RepositoryPolicyTest` | `test` |
| POM scopes and allowlists | `DependencyPolicyTest` | `test` |
| Kernel lane classpath | `KernelLaneTest` | `test` (kernel module) |
| Platform ports and catalog rendering | `PaperTextBackendTest`, `PaperSchedulerTest` | `test` (platform module) |
| End-to-end activation, listeners, tasks, close | `ZeroIntegrationTest` (MockBukkit) | `test` (distribution) |
| Self-contained POM, third-party-free JAR, size budget | `PublishArtifactIT` | `verify` (Failsafe) |
| Structure report | `StructureReportIT` | `verify` (Failsafe) |

## 3. Zero baseline

This repository has no structural baseline file and never will. Any violation fails the build.
Exceptions exist only as an accepted ADR plus a row in [`debt.md`](debt.md) with an owner, a created
version, an expiry version and an exit condition. Expired rows fail `RepositoryPolicyTest`; an
exception never crosses a major version and never covers a whole package or slice.

## 4. Deferred work

1. `.internal` signature leakage (`ARCH-Z08`) still needs a bytecode/signature scan.
2. Public method budget enforcement (`ARCH-Z13` remainder).
3. Full classloader/unload double-instance test (`ARCH-Z06` remainder).
4. `plugin.yml libraries` and `paper-plugin.yml loader` real-server runs (`ARCH-Z10` remainder);
   the relocation smoke now loads a relocated JAR and the real-server script is wired to
   `PAPER_DOWNLOAD_URL`.
5. Japicmp report-only comparison for 0.x releases.
6. A real-client UI interaction test; the dialog presenter is fake-tested and the release UAT covers
   the live path.
7. API status promotion review. `ARCH-Z07` records a status but nothing reviews it: all 66 types are
   `experimental`. The per-release review is described in `current-tree.md` §5; it is not automated
   yet.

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
