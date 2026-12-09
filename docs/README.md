# Documentation map

Status: living index. Baseline: `0.5.0` (M8). Owner: docs owner. Review: every release and
whenever a document moves.

This directory holds the reviewable design and decision records. Everything here is tracked; unlike
the parent UltiTools repository, there is no local-only portion of `docs/`.

## Documents

| Document | Audience | Single source of truth for | Update trigger | Owner |
| --- | --- | --- | --- | --- |
| [`../README.md`](../README.md) / [`../README.zh-CN.md`](../README.zh-CN.md) | plugin authors | introduction, build, roadmap | API/usage change | release owner |
| [`../PROJECT.md`](../PROJECT.md) | contributors and coding agents | invariants, build, workflow | build/CI/process change | maintainer |
| [`../COMPATIBILITY.md`](../COMPATIBILITY.md) | plugin authors, operators | platform promises, classloading, reload, capacity, versioning | every release | release owner |
| [`../CONTRIBUTING.md`](../CONTRIBUTING.md) | contributors | how to propose and land a change | workflow change | maintainer |
| [`ultikits-zero-design.md`](ultikits-zero-design.md) | maintainers | product intent, layers, slices, API draft, milestones | design decision | architecture owner |
| [`adr/`](adr/README.md) | maintainers | one structural decision per record | new structural decision | decision owner |
| [`architecture/owners.md`](architecture/owners.md) | maintainers, reviewers | slice ownership and review routing | owner change | maintainer |
| [`migration/ultitools.md`](migration/ultitools.md) | UltiTools module authors | compiling migration table and examples | public API or migration change | release owner |
| [`cookbook.md`](cookbook.md) | plugin authors | recipes for the domain services outside the core | new recipe | docs owner |
| [`deprecation.md`](deprecation.md) | maintainers | deprecation and breaking-change ledger | public API change | API owner |
| [`quickstart.md`](quickstart.md) | plugin authors | shade/Central/libraries/loader setup | access-mode change | docs owner |
| [`architecture/rules.md`](architecture/rules.md) | maintainers, reviewers | rule inventory, checker status, current scope | rule implementation change | architecture owner |
| [`architecture/current-tree.md`](architecture/current-tree.md) | maintainers, reviewers | shipped package map, port inventory, design-to-implementation differences, drift log | package, port or release change | architecture owner |
| [`architecture/ultitools-gap-audit.md`](architecture/ultitools-gap-audit.md) | maintainers, reviewers | UltiTools comparison, closed gaps and deferred capabilities | comparison baseline or scope change | architecture owner |
| [`architecture/debt.md`](architecture/debt.md) | maintainers | exceptions with owners and expiry | new exception or cleanup | architecture owner |
| [`error-codes/README.md`](error-codes/README.md) | plugin authors, operators | error-code segments and catalog | new code | diagnostics owner |
| [`benchmarks.md`](benchmarks.md) | maintainers | benchmark methodology and smoke baseline | hot-path or release change | performance owner |
| [`releases/`](releases/) | plugin authors, operators | release notes per version | every release | release owner |

## Reading order

1. `README.md` — what the project is and where it is going.
2. `PROJECT.md` — the rules a change must satisfy.
3. `docs/ultikits-zero-design.md` — why the rules exist.
4. `docs/adr/` — the accepted structural decisions.
5. `docs/architecture/owners.md`, `rules.md`, `current-tree.md`, `debt.md` — who owns what, what is
   checked, what actually shipped, what is owed.
6. `COMPATIBILITY.md` — what consumers may rely on.

## Single-source rules

- Behaviour and compatibility live in `COMPATIBILITY.md`; structure and governance live in
  `PROJECT.md` and `docs/architecture/`.
- The seed design document is the intent source. It was written against the UltiTools snapshot on
  2026-12-08 and is tracked here as a historical record; where it conflicts with an accepted ADR or
  `migration/ultitools.md`, the ADR/migration document wins. In particular, the seed's appendix B
  and its `zero.data` example are superseded by ADR-0007 and `docs/migration/ultitools.md`.
- Do not duplicate a table or a number across documents. Link to the owner document.
- Numbers need a command or a snapshot date.

## Generated records

| File | Produced by | Committed? |
| --- | --- | --- |
| `compatibility/api-index.json` | `ApiIndexTest` with `-Dzero.api-index.write=true` | **yes** |
| `distributions/distribution-universal/target/structure-report.md` / `.json` | `StructureReportIT` during `verify` | no |
| `distributions/distribution-universal/target/UltiKits-Zero-<version>.jar` | jar + shade | no |
| `distributions/distribution-paper/target/UltiKits-Zero-Paper-<version>.jar` | jar + shade | no |
| `distributions/distribution-folia/target/UltiKits-Zero-Folia-<version>.jar` | jar + shade | no |
| `distributions/distribution-universal/.flattened-pom.xml` | flatten plugin | no |

The deprecation ledger and japicmp reports are release artifacts; `rules.md` records their exact
status rather than pretending they exist.

## Note on the seed document

`ultikits-zero-design.md` describes a new library, originally drafted while the UltiTools repository
was the working tree. Its statement that "this repository does not implement the library" refers to
that parent snapshot; **this** repository is the implementation. Do not edit the seed document to
match the implementation — supersede it through ADRs and update `rules.md` instead.
