# Contributing to UltiKits Zero

Choose the verification steps that match your change. A plugin author looking for the first build
can start with the [quick start](docs/quickstart.md). For issues, include the smallest reproduction,
the artifact and loading method, and [redacted diagnostics](docs/error-codes/README.md).

## 1. Before you start

- Read [`PROJECT.md`](PROJECT.md) (invariants and workflow) and
  [`docs/architecture/rules.md`](docs/architecture/rules.md) (what the gates check).
- Read the relevant ADR in [`docs/adr/`](docs/adr/README.md). If your change contradicts one, write a
  new ADR that supersedes it instead of editing history.
- Check the design document's non-goals before proposing a feature. "UltiTools has it" is not a
  reason to add it here.

## 2. Prerequisites

Use JDK 25 and point `JAVA_HOME` at that installation. The Maven wrapper pins 3.9.11.
Use `mvnw.cmd` on Windows. The first build downloads the wrapper and dependencies.
For documentation work, CI uses Node.js 24 and the pnpm version in [package.json](website/package.json).
Python 3.8+ and unzip are useful for building the project embedded in the quick start.

## 3. Build, format and test

Run from the repository root. Start with the smallest relevant module while iterating.

```bash
./mvnw --version
./mvnw -B -ntp -pl kernel test
./mvnw -B -ntp -pl bootstrap -am test
./mvnw -B -ntp clean verify
```

The full reactor needs `verify` on a clean checkout. The `qa` coverage gate consumes JaCoCo
reports written by earlier modules at `verify`. A root `test` can miss these reports or reuse
old ones. Use `./mvnw spotless:apply` to format Java changes and inspect the diff before committing.
For packaging or class loading changes, also run `./mvnw -B -ntp -P relocation verify`.

Check the [rule inventory](docs/architecture/rules.md) before changing a check. A rule change
requires an ADR and an implementation in the same pull request. Keep budgets and test coverage intact.

### Public API changes

Document audience, lifecycle, thread requirements and `@since`. Check that the declaration belongs
to a contract package, then regenerate the index and inspect the diff.

```bash
./mvnw -B -ntp -pl qa -am test -Dzero.api-index.write=true
git diff -- compatibility/api-index.json
```

Review the [migration guide](docs/migration/ultitools.md), [ledger](docs/deprecation.md),
[API reference](website/content/docs/en/api-reference/index.mdx), guide examples and changelog together.
If a slice is split across several reference pages, assign the new type to one catalog in
[the shared source map](website/docs.config.mjs). Verify again without the write flag.

### Sample plugins and quick start

The examples and [benchmarks](benchmarks/README.md) build separately against the installed artifact.
From a fresh checkout, run the following to reproduce the sample job.

```bash
./mvnw -B -ntp install
./mvnw -B -ntp -f examples/zero-plain/pom.xml package
./mvnw -B -ntp -f examples/zero-demo/pom.xml package
./mvnw -B -ntp -f examples/zero-demo-libraries/pom.xml package
python3 scripts/quickstart.py
unzip target/hello-zero.zip -d target
./mvnw -B -ntp -f target/hello-zero/pom.xml package
```

The last build produces a relocated test plugin. [Verify it on Paper](docs/quickstart.md#build-and-verify).
The [plain](examples/zero-plain/README.md) and [demo](examples/zero-demo/README.md) POMs produce thin
JARs. Follow their packaging instructions before testing. The [libraries example](examples/zero-demo-libraries/README.md)
also requires a resolvable version on the server.

### Documentation site

Edit the [source documents](docs/README.md) or the English and Simplified Chinese articles in
`website/content/docs/`. Register new pages in each locale’s `meta.json`. Sync replaces
`website/content/generated/` and `website/content/generated-assets/`. Run the commands below sequentially.

```bash
cd website
pnpm install --frozen-lockfile
pnpm types:check
pnpm build
```

For editing, local preview and project-path checks, follow the [site workflow](website/content/docs/en/development/docs-site.md).

## 4. Branches and commits

- Branch names: `feat/<slice>-<description>`, `fix/<slice>-<description>`, `docs/<description>`,
  `chore/<description>`.
- Do not push directly to `main`.
- Conventional Commits, one logical change per commit, for example:

```text
feat(command): compile subcommand trees at validation
fix(config): preserve unknown keys when writing defaults
docs(architecture): record the compaction decision
ci: cache the Maven repository by POM hash
```

- Keep a pull request under roughly 400 net lines unless it is a structural change; explain the
  exception in the description.

## 5. Pull request requirements

Fill in the pull-request template GitHub loads for this repository (the organization default). In particular:

- state the layer and slice of the change;
- list any new public type (include its API index entry);
- confirm no `.internal` type entered a public signature;
- confirm no new platform type, `Bukkit.*` call, static mutable state, `ThreadLocal`,
  package-name string, relative resource path or `ServiceLoader`;
- confirm no runtime dependency or published-POM change;
- list the tests you ran and their actual results;
- update the error catalog, docs and changelog when behaviour changes.

Structural changes (layer, slice, module, rule, public entry point) require an ADR in
`docs/adr/` with a review date. Debt must be recorded in
[`docs/architecture/debt.md`](docs/architecture/debt.md) with an owner and an expiry version.

## 6. Review routing

Request the [reviewers for each affected slice](docs/architecture/owners.md). Include the
maintainer for a public API or structural change and the release owner for release work.

## 7. Language and documentation style

- Code, comments, javadoc and commit messages: English-first.
- User guides: English-first; the Chinese translation may lag but must say so.
- The seed design document stays Chinese; ADRs are Chinese with an English summary and the template
  in [`docs/adr/README.md`](docs/adr/README.md).
- One fact, one place. Link to the single source instead of copying it.
- Numbers in documents need a command or a snapshot date.

## 8. Definition of Done

Use the [completion checklist](PROJECT.md#8-definition-of-done) and report which checks ran, failed or were skipped.
