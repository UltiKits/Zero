---
title: "Development"
description: "Start here to change the library, run the gates or maintain a release."
---

Start with the [contribution guide](./contributing.md) and the [repository rules](./build-and-gates.md).
From the repository root, set `JAVA_HOME` to JDK 25 and run the wrapper.

```bash
./mvnw --version
./mvnw -B -ntp clean verify
```

The structure report is in `distribution/paper/target/structure-report.md`.
For a failing check, use the [rule inventory](./architecture-rules.md) to find the test
class, responsible reviewer and any limits to its coverage.

## Plan a change

| Change | Read first | Check before review |
| --- | --- | --- |
| Component or platform behavior | [Module and port map](./repository-tree.md) · [Owners](./owners.md) | Unit tests, bootstrap integration tests and the [compatibility policy](/docs/advanced/compatibility) |
| Public signature | [API index](https://github.com/UltiKits/Zero/blob/main/compatibility/api-index.json) · [Deprecations](./deprecation.md) | Javadoc, examples, migration notes, [API reference](../api-reference/index.mdx) |
| Failure or diagnostic | [Error codes](./error-codes.md) | A trigger test and recovery instructions |
| Rule, module or entry point | [Decisions](./adrs/index.md) · [Debt ledger](./technical-debt.md) | Decision record, enforcement and non-vacuity tests |
| Performance-sensitive code | [Benchmarks](./benchmarks.md) | Before and after measurements on comparable hardware |
| Documentation | [Site workflow](./docs-site.md) · [Document ownership](https://github.com/UltiKits/Zero/blob/main/docs/README.md) | Source links, generated catalogs and a static build |
| Release | [Release checklist](./releases/index.md) · [Changelog](./changelog.md) | Artifact isolation, upgrade path and actual publication status |

## Read the history

The [original design](./design-record.md) explains the goals behind the library.
Use the [decision index](./adrs/index.md) to follow later changes to module names,
platform support, the public surface and lifecycle. The
[UltiTools comparison](./ultitools-gap-audit.md) records which capabilities
remain outside Zero.
