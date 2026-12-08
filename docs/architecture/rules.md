# Rule inventory and checker status

Status: living document. Baseline: `0.1.0` (M0). Owner: architecture owner. Review: every
rule change and every release.

This page is the single source of truth for **which rules are executable today**. The design
document states the intended rule set; this page states what the build actually enforces, so a rule
that is still planned cannot be mistaken for a green check.

The rule budget is 20. Adding a rule requires an ADR, a checker, and a green current tree in the same
pull request; there is no "rule plus baseline" path.

## 1. Rule status

Legend: **implemented** = a failing check exists and a fixture proves it fires; **partial** = part of
the rule is executable and the remainder is listed in §4; **deferred** = documented but not executable
yet.

| ID | Rule | Mechanism | Gate | Status |
| --- | --- | --- | --- | --- |
| `ARCH-Z01` | `kernel` imports no `org.bukkit` / `io.papermc` / `com.mojang` / `net.minecraft`, calls no `Bukkit.*` | module classpath + ArchUnit | `ArchitectureTest#kernelIsPlatformFree` | implemented |
| `ARCH-Z02` | Layer direction `bootstrap → platform → game → kernel`; no reverse edge | module graph + ArchUnit `LayeredArchitecture` | `DependencyPolicyTest`, `ArchitectureTest#layersRespectDependencyDirection` | implemented |
| `ARCH-Z03` | Cross-slice imports go through contract packages; no `.internal` leakage | ArchUnit | `ArchitectureTest#internalPackagesDoNotLeakAcrossSlices` | implemented; `bootstrap` is exempt as the composition root (ADR-0006) |
| `ARCH-Z04` | Slices are free of cycles | ArchUnit `SlicesRuleDefinition` | `ArchitectureTest#slicesAreFreeOfCycles` | implemented |
| `ARCH-Z05` | `Bukkit.*` only in `platform` and `bootstrap` | ArchUnit | `ArchitectureTest#bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap` | implemented |
| `ARCH-Z06` | No static mutable registries; `ThreadLocal` cleaned or absent | source scan | `SourceRulesTest` | partial: `ThreadLocal` is banned outright and static mutable fields are scanned; the two-instance/unload test is M1 |
| `ARCH-Z07` | Every public type has an API-index entry, status, `@since`, javadoc | generated API index + Javadoc scan | `ApiIndexTest` | implemented at 59/60 types; the committed `compatibility/api-index.json` must match the sources |
| `ARCH-Z08` | `.internal` types never appear in stable/provisional signatures | bytecode/signature scan | none yet | deferred to M1 with the API index |
| `ARCH-Z09` | Platform types stay inside the controlled list; no CraftBukkit/NMS reflection | ArchUnit + source scan | `ArchitectureTest`, `SourceRulesTest` | partial: kernel purity, `platform.data` purity and `setAccessible` (container, platform adapters and the data binder) are executable; the signature allowlist needs the API index |
| `ARCH-Z10` | No package-name literals, relative resource paths or `ServiceLoader`; resources use absolute paths | source scan + relocation IT | `SourceRulesTest`, `RelocationIT` | implemented: the JAR contains only `com/ultikits/zero` classes |
| `ARCH-Z11` | Published POM has no dependencies; only Paper/Adventure appear as `provided`; no agent | Enforcer + POM/JAR tests | `pom.xml`, `DependencyPolicyTest`, `PublishArtifactIT` | implemented |
| `ARCH-Z12` | Banned package names; every contract package has `package-info.java` | source scan + policy test | `SourceRulesTest`, `RepositoryPolicyTest` | implemented |
| `ARCH-Z13` | File ≤ 600 lines; public method budget ≤ 20/30 | source scan | `SourceRulesTest` | partial: file length is checked; the method budget is M1 |
| `ARCH-Z14` | Every registration goes through the registration ledger | ledger + tests | `RegistrationLedgerTest`, `ZeroIntegrationTest` | implemented for commands, listeners and tasks; UI sessions register through the same ledger in M4 |
| `ARCH-Z15` | `kernel` tests load no Paper; every slice has a server-free test | module classpath + CI | `KernelLaneTest`, `CommandCompilerTest`, `PaperTextBackendTest`, `PaperSchedulerTest`, `ItemsTest`, `DataStoreTest`, `UiIntegrationTest`, `ZeroIntegrationTest` | partial: every implemented slice has a lane; UI tests need MockBukkit because the port returns Bukkit types |
| `ARCH-Z19` | Rich items keep a stable marker and a JSON snapshot; rendering is reversible | item tests | `ItemsTest` | implemented |
| `ARCH-Z20` | Data declarations are validated, corrupt files quarantined and writes atomic | data tests | `DataStoreTest` | implemented |
| `ARCH-Z21` | UI clicks are cancelled, sessions are removed on quit and forms collect required fields | UI tests | `UiIntegrationTest` | implemented; forms use the Paper chat event |
| `ARCH-Z17` | Command declarations are validated before registration; duplicate roots are rejected | compiler + tests | `CommandCompilerTest`, `ZeroIntegrationTest` | implemented |
| `ARCH-Z18` | Configuration validates before mutation; missing keys are written with comments and unknown keys survive | binder + tests | `ZeroIntegrationTest` | implemented; the dedicated binder tests expand in M5 |
| `GOV-Z05` | Release, Javadoc and coverage gates run on every tag and on `main` | CI + release workflow | `pom.xml`, `.github/workflows/release.yml` | implemented |
| `ARCH-Z16` | No runtime download, `System.exit`, global executor or external process | source scan | `SourceRulesTest` | implemented |
| `GOV-Z01` | Structural changes have an ADR with resolvable references | review process | PR template | partial: the process is documented; the automated reference check is M1 |
| `GOV-Z02` | API index, deprecation ledger, migration table and changelog stay consistent | consistency test | none yet | deferred with the API index |
| `GOV-Z03` | Error codes are unique, in a declared segment and catalogued | policy test | `RepositoryPolicyTest#errorCodeCatalogIsConsistent` | implemented |
| `GOV-Z04` | PR and release checklists and changelog stay in sync; release tags are signed | CI + release workflow | `.github/workflows/release.yml`, `docs/releases/` | partial: the tag-driven release workflow is live; signing remains an operator step |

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

The M0 skeleton intentionally defers items that need production types or external servers:

1. The `platformTypes` allowlist and signature scan (`ARCH-Z08`, `ARCH-Z09` remainder).
2. Registration ledger and its source scan (`ARCH-Z14`).
3. Double-instance and classloader-unload tests (`ARCH-Z06`).
4. Public method budget enforcement (`ARCH-Z13` remainder).
5. Relocation and `plugin.yml libraries` integration tests (`ARCH-Z10` remainder).
6. Japicmp and coverage thresholds (release gate).
7. ADR reference resolution and release automation (`GOV-Z01`, `GOV-Z04` remainder).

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

`archRule.failOnEmptyShould=false` in
`ultikits-zero-distribution/src/test/resources/archunit.properties` keeps the empty M0 skeleton
buildable. It is recorded as `DEBT-Z001` and expires at `0.2.0`. Every rule is nevertheless proven
non-vacuous by its self-test, so the override does not hide a broken checker.
