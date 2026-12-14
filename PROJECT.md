# Building and maintaining UltiKits Zero

Status: living document. Baseline: `0.9.0` (temporary listeners and execution contexts). Owner: maintainer.
Review: every release and whenever the build, CI or branch workflow changes.

This file is the single source of truth for **how the repository is built and changed**. Product
intent lives in [`docs/ultikits-zero-design.md`](docs/ultikits-zero-design.md); behaviour promises live
in [`COMPATIBILITY.md`](COMPATIBILITY.md); rule status lives in
[`docs/architecture/rules.md`](docs/architecture/rules.md).

## 1. Non-negotiables

The build checks these constraints to the extent recorded in the [rule inventory](docs/architecture/rules.md).
Exceptions require an ADR and an expiring debt entry.

1. **Four layers.** The platform layer contains `data`, `bukkit` and `paper`; `bootstrap` is the
   composition root and `paper` depends on it. `kernel` has no `paper-api` on its classpath, `api`
   has no implementation module, and the `bootstrap` **compile** classpath contains no implementation
   module (`ARCH-Z22`). The resulting graph is `paper → bootstrap → api → kernel` and
   `paper → bukkit → data → api → kernel`. The `qa` module sits outside the layers: it carries the
   repository gates and ships no production classes.
2. **Eight owned slices.** `runtime`, `command`, `config`, `text`, `item`, `data`, `ui`, `entry`.
   A slice may import another slice's contract packages (its root package, `.spi` and declared
   subpackages such as `.annotation`); it may never import another slice's `.internal` package.
3. **`.internal` is not public API.** Another slice may not import it; the composition root and the
   two platform entry packages may instantiate lower-layer internals (ADR-0006, ADR-0014).
4. **The root package holds exactly two types:** `Zero` and `ZeroBuilder`. `ZeroPlugin` lives in
   `com.ultikits.zero.platform.paper` and is the Paper-family entry base class (ADR-0022).
5. **No static mutable state, no static registries, no `getInstance()`.** Every plugin owns its
   `Zero` instance. Static members are constants, pure functions or immutable stateless singletons.
6. **No third-party runtime dependency.** Every published POM has no `<dependencies>`; only
   `paper-api` and Adventure appear as `provided` in the build. Never shade `org.bukkit`, `net.kyori`,
   `com.google`, `io.papermc`, `org.yaml`, `com.mojang` or JetBrains annotations into an artifact.
7. **No `ServiceLoader`, `META-INF/services`, package-name string literals, relative resource paths,
   runtime downloads or Bukkit internals.** Shade relocation only rewrites bytecode references.
8. **No `Bukkit.*` static call outside `platform` and `bootstrap`.** `platform` includes the
   `bukkit` and `paper` modules. Direct Bukkit use by consumer plugins is always allowed; the rule
   constrains this library's layers, not its users.
9. **One published coordinate:** `com.ultikits:UltiKits-Zero-Paper`, which carries the Paper and
   Folia runtime backends and the composition root. Internal modules, `qa` and the `distribution`
   aggregator never deploy.
10. **No baseline file.** A rule violation fails the build; exceptions are ADR + debt rows with an
    owner, an expiry version and an exit condition.

## 2. Toolchain

| Item | Value |
| --- | --- |
| JDK | 25 (Temurin in CI); `JAVA_HOME` must point at JDK 25 |
| Maven | 3.9.11 via `./mvnw` (no global install required) |
| Paper API | `26.3.build.258-stable` (`provided`) |
| Adventure | `5.2.0` (`provided`) |
| Formatter | Spotless 3.12.0 + google-java-format 1.32.0, AOSP style |
| Test stack | JUnit 6.1.3, AssertJ 3.27.7, ArchUnit 1.5.1 |

`google-java-format` fixes its column limit at 100 characters; the design document's 120 is not
configurable with this formatter. **Formatting authority is Spotless**; the AOSP style gives the
required 4-space indentation.

## 3. Build commands

```bash
export JAVA_HOME=/path/to/jdk-25

./mvnw -B -ntp clean verify                 # full gate set: Enforcer, tests, package, POM/JAR ITs, Spotless
./mvnw -B -ntp -pl bootstrap -am test        # activation, integrations and upstream tests
./mvnw -B -ntp -pl kernel test              # kernel lane: no Paper on the classpath
./mvnw -B -ntp -pl bootstrap -am dependency:tree -Dscope=compile   # composition root: no implementation on the compile classpath
./mvnw -B -ntp -pl distribution/paper -am verify
./mvnw spotless:apply                        # rewrite Java sources with the canonical format
cd website && pnpm install --frozen-lockfile && pnpm build   # docs site (static export)
```

Use `verify` when the reactor includes the `qa` gates. The coverage test reads the reports from
upstream modules, which generate them in their `verify` phase. Standalone examples,
the tutorial project and benchmarks have [separate build steps](CONTRIBUTING.md#sample-plugins-and-quick-start).

### Outputs

| File | Produced by |
| --- | --- |
| `distribution/paper/target/structure-report.md` / `.json` | `StructureReportIT` |
| `distribution/paper/target/UltiKits-Zero-Paper-<version>.jar` | jar + shade |
| `distribution/paper/target/UltiKits-Zero-Paper-<version>-sources.jar` | source plugin |
| `distribution/paper/.flattened-pom.xml` | flatten plugin (gitignored) |

## 4. Gate map

| Gate | Location | Blocks |
| --- | --- | --- |
| JDK/Maven/upper-bound/banned dependencies | `pom.xml` (Enforcer) | `validate` |
| Layer direction and back edges | module dependency graph + Enforcer | `validate` |
| POM scopes and allowlists | `DependencyPolicyTest` | `test` |
| Layers, slices, cycles, internal leaks, kernel purity, data purity, Bukkit access, root package, bootstrap abstraction | `ArchitectureTest` | `test` |
| Gate non-vacuity | `ArchitectureRuleSelfTest`, `SourceRulesSelfTest` | `test` |
| Forbidden APIs, package names, resource paths, static state, file length | `SourceRulesTest` | `test` |
| Contract package documentation, docs presence, ADR shape, error catalog, debt expiry | `RepositoryPolicyTest` | `test` |
| Kernel lane has no Paper | `KernelLaneTest` + CI | `test` |
| Self-contained published POM, third-party-free JAR, size budget, platform isolation | `PublishArtifactIT` (one per distribution) | `verify` |
| Structure report | `StructureReportIT` | `verify` |
| Formatting | Spotless | `verify` |
| Public platform-type allowlist | `PlatformTypeAllowlistTest` | `test` |
| Documentation version/ADR consistency | `DocumentationConsistencyTest` | `test` |
| Relocated JAR class loading | `RelocationIT` (profile `relocation`) | CI relocation job |
| Coverage reports and aggregate threshold | JaCoCo per-module reports + `CoverageGateTest` | `verify` |
| Aggregated Javadoc | `maven-javadoc-plugin` | `verify` |
| Central publishing profile | `maven-gpg-plugin`, `central-publishing-maven-plugin` | `release` profile / tag |
| Quick-start project and standalone samples | `scripts/quickstart.py` and example POMs | CI sample job |
| Documentation site build, type-check and internal links | `website/scripts/sync-docs.mjs` + `next build` (`.github/workflows/docs.yml`) | Docs workflow |

The detailed rule inventory and current status are in [`docs/architecture/rules.md`](docs/architecture/rules.md).

## 5. Branch, commit and review workflow

- Branches: `feat/<slice>-<desc>`, `fix/<slice>-<desc>`, `docs/<desc>`, `chore/<desc>`. Do not push
  directly to `main` after the initial scaffold.
- Commits: Conventional Commits with a slice scope where possible, e.g. `feat(command): ...`,
  `fix(config): ...`, `docs(architecture): ...`, `ci: ...`. One logical change per commit.
- Pull requests: target `main`, keep the net change under ~400 lines unless structural, and fill the
  PR template. Structural PRs state the ADR number in the description.
- Review routing: the owning slice reviewer plus one reviewer; cross-slice changes require all
  involved owners; public API, layer, slice or module changes require maintainer approval.
- Merge: squash with the PR number retained; no force-push to shared branches.
- Changes to a rule, a layer, a slice, the module topology, or a public entry point require an ADR.
  A new rule must make the current tree pass in the same PR; there is no "rule plus baseline" path.

## 6. Documentation rules

- Code, comments, javadoc and commit messages are English-first. User guides are English-first with
  a Chinese translation that may lag but must be marked as such.
- The seed design document stays Chinese; ADRs are Chinese with an English summary and follow the
  template in [`docs/adr/README.md`](docs/adr/README.md).
- One fact, one place. Link instead of copying.
- Follow the [document map](docs/README.md) and [site workflow](website/content/docs/en/development/docs-site.md).
  Edit articles in `website/content/docs/` and list them in each locale’s `meta.json`. Keep shared sources in `website/docs.config.mjs`.
- Every public type must carry `@since`, audience, lifecycle and thread contract, and an
  API-index entry before it is considered stable.

## 7. Instructions for coding agents

1. Read this file, `COMPATIBILITY.md`, `docs/architecture/rules.md` and the relevant ADR before
   editing. The seed design document is the intent source, not executable truth.
2. Run `./mvnw -B -ntp clean verify` with JDK 25 before declaring any task done. Do not skip a gate,
   lower a budget or edit a test to make a violation disappear.
3. Never add a runtime dependency, a `Bukkit.*` call outside `platform`/`bootstrap`, a static mutable
   field, a project package-name string or a `ServiceLoader` entry. The only permitted runtime probe
   is the Folia class check in `PaperPlatforms` (ADR-0014, ADR-0022). If a task seems to need another one,
   stop and write an ADR instead.
4. Do not edit generated files (`target/`, `.flattened-pom.xml`) and do not commit build output.
5. Keep `docs/architecture/rules.md`, the error catalog and the changelog in sync with behaviour
   changes in the same commit.
6. Preserve `.gitattributes` line endings: LF everywhere except `*.cmd` and `*.bat`.

## 8. Definition of Done

A change is done only when:

- it lives in the correct layer and slice, and every gate is green;
- new public API has an index entry, `@since`, audience, lifecycle and thread contract;
- unit tests plus at least one integration test cover the slice;
- error codes, documentation and the changelog are updated;
- performance budgets (startup, JAR size, main-thread blocking) are unaffected;
- every module with main code produces a JaCoCo report and the aggregate coverage gate is green;
- the published distribution builds one self-contained artifact and its artifact ITs pass;
- no new debt was added, or an ADR and an expiring debt row were added with it;
- the example plugin or cookbook has a runnable snippet.
