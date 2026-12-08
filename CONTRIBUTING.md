# Contributing to UltiKits Zero

Status: living document. Baseline: `0.1.0-SNAPSHOT`. Owner: maintainer. Review: when the workflow changes.

Thanks for helping. This repository treats its architecture rules as part of the product, so the
contribution process is deliberately explicit.

## 1. Before you start

- Read [`PROJECT.md`](PROJECT.md) (invariants and workflow) and
  [`docs/architecture/rules.md`](docs/architecture/rules.md) (what the gates check).
- Read the relevant ADR in [`docs/adr/`](docs/adr/README.md). If your change contradicts one, write a
  new ADR that supersedes it instead of editing history.
- Check the design document's non-goals before proposing a feature. "UltiTools has it" is not a
  reason to add it here.

## 2. Prerequisites

- JDK 25 (`JAVA_HOME` must point at it; the Enforcer rejects other JVMs).
- No global Maven: use `./mvnw`, which pins Maven 3.9.11.
- Network access on the first build (wrapper and dependency download).

## 3. Build, format and test

```bash
export JAVA_HOME=/path/to/jdk-25

./mvnw -B -ntp test            # fast gate
./mvnw spotless:apply          # apply the canonical Java format
./mvnw -B -ntp clean verify    # everything the CI runs
./mvnw -B -ntp -pl ultikits-zero-kernel test   # kernel lane, no Paper on the classpath
```

Do not bypass a failing gate. If a rule is wrong, change the rule through the ADR process in the
same pull request; do not edit the test, lower a budget or add an exclusion.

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

Fill in [`.github/pull_request_template.md`](.github/pull_request_template.md). In particular:

- state the layer and slice of the change;
- list any new public type (it needs an API index entry from M1 on);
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

| Change | Reviewers |
| --- | --- |
| One slice, no public API change | slice owner + one reviewer |
| Cross-slice | all involved slice owners; architecture owner decides the boundary |
| Public API | API owner + maintainer |
| Structure (layer/slice/module) | ADR + architecture owner + maintainer |
| Release | release owner checks API index, migration table, changelog, javadoc and POM |

## 7. Language and documentation style

- Code, comments, javadoc and commit messages: English-first.
- User guides: English-first; the Chinese translation may lag but must say so.
- The seed design document stays Chinese; ADRs are Chinese with an English summary and the template
  in [`docs/adr/README.md`](docs/adr/README.md).
- One fact, one place. Link to the single source instead of copying it.
- Numbers in documents need a command or a snapshot date.

## 8. Definition of Done

See [`PROJECT.md` §8](PROJECT.md#8-definition-of-done). A change that only "works locally" is not done.
