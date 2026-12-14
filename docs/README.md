# Documentation map

[English](../README.md) · [简体中文](../README.zh-CN.md) · [中文导读](../website/content/docs/zh-CN/%28documentation%29/getting-started/index.mdx) · [Documentation site](https://ultikits.github.io/Zero/)

Use this map to read the documentation for the version you checked out. The published site
follows `main`. A release note describes a version's changes, and the Maven repository
determines whether a server can resolve it.

## Plugin authors

| Goal | Start here | Continue with |
| --- | --- | --- |
| Ship a first command | [Requirements](../website/content/docs/en/%28documentation%29/getting-started/requirements.md) · [Quick start](quickstart.md) | [First-run checks](../website/content/docs/en/%28documentation%29/getting-started/troubleshooting.md) · [Next steps](../website/content/docs/en/%28documentation%29/getting-started/next-steps.md) |
| Keep a JavaPlugin lifecycle | [Incremental adoption](../website/content/docs/en/%28documentation%29/getting-started/progressive-adoption.md) | [Plain plugin](../examples/zero-plain/README.md) |
| Choose how to package Zero | [Distribution and loading](../website/content/docs/en/%28documentation%29/core-concepts/platform-and-access-modes.md) | [Shade](quickstart.md#package-zero-with-maven-shade) · [Libraries sample](../examples/zero-demo-libraries/README.md) · [Paper loader](quickstart.md#paper-plugin-loader) |
| Build a feature | [Task guides](../website/content/docs/en/%28documentation%29/guides/index.md) · [Cookbook](cookbook.md) | [Demo plugin](../examples/zero-demo/README.md) |
| Look up a type or method | [API reference](../website/content/docs/en/api-reference/index.mdx) | [Public type index](../compatibility/api-index.json) |
| Understand startup and shutdown | [Core concepts](../website/content/docs/en/%28documentation%29/core-concepts/index.md) | [Lifecycle](../website/content/docs/en/%28documentation%29/core-concepts/lifecycle.md) · [Injection](../website/content/docs/en/%28documentation%29/core-concepts/dependency-injection.md) |
| Choose an execution context | [Runtime and threading](../website/content/docs/en/%28documentation%29/core-concepts/runtime-and-threading.md) | [Folia and regions](../website/content/docs/en/%28documentation%29/advanced/folia-and-regions.md) · [Execution reference](../website/content/docs/en/api-reference/execution.mdx) |
| Integrate a custom platform | [Advanced topics](../website/content/docs/en/%28documentation%29/advanced/index.md) | [SPI adapters](../website/content/docs/en/%28documentation%29/advanced/spi-and-adapters.md) · [Custom platforms](../website/content/docs/en/%28documentation%29/advanced/custom-platform.md) |
| Port an existing plugin | [UltiTools migration](migration/ultitools.md) | [Zero upgrade ledger](deprecation.md) |

## Operators and maintainers

- **Before deployment**, check [server and class loading support](../COMPATIBILITY.md),
  [Folia ownership](../website/content/docs/en/%28documentation%29/advanced/folia-and-regions.md) and [data capacity](../website/content/docs/en/%28documentation%29/advanced/performance-and-capacity.md).
- **When a plugin fails**, match the symptom to the [diagnosis guide](../website/content/docs/en/%28documentation%29/guides/errors.md)
  and the [error catalog](error-codes/README.md).
- **Before upgrading**, read the [release index](../website/content/docs/en/development/releases/index.md) and
  [changelog](../CHANGELOG.md). Back up the plugin data folder before changing schemas.

## Contributors

Start with [Contributing](../CONTRIBUTING.md) and [Project rules and build commands](../PROJECT.md).
Use the [development index](../website/content/docs/en/development/index.md) for the review and release workflow.

| If a change affects… | Update or consult | Reviewer |
| --- | --- | --- |
| Supported behavior, servers or class loading | [Compatibility](../COMPATIBILITY.md), quick start, samples and both READMEs | Release owner |
| A public API | [Type index](../compatibility/api-index.json), Javadoc, guide, reference, migration and deprecation notes | API owner |
| Diagnostics | [Error codes](error-codes/README.md) and trigger tests | Diagnostics owner |
| Module boundaries or a structural rule | [Current tree](architecture/current-tree.md), [rules](architecture/rules.md), [decisions](adr/README.md), [debt](architecture/debt.md) | Architecture owner and [slice owners](architecture/owners.md) |
| UltiTools parity | [Comparison](architecture/ultitools-gap-audit.md) and [migration guide](migration/ultitools.md) | Architecture and release owners |
| Startup or a hot path | [Benchmark method](benchmarks.md) and [JMH harness](../benchmarks/README.md) | Performance owner |
| A release | [Release checklist](../website/content/docs/en/development/releases/index.md), [notes](releases/) and [changelog](../CHANGELOG.md) | Release owner |
| Documentation or site routing | [Site workflow](../website/content/docs/en/development/docs-site.md), [shared source map](../website/docs.config.mjs) and [local setup](../website/README.md) | Documentation owner |

The [original design](ultikits-zero-design.md) records the Chinese proposal written against
UltiTools on 2026-12-08. Preserve that history. Accepted decisions and the current tree describe
the implementation. In particular, use [ADR-0007](adr/0007-data-slice-and-async-json.md) and
the [migration guide](migration/ultitools.md) in place of the original data example and appendix B.

## Source files and generated output

Edit the repository Markdown or MDX linked above. List site articles in the corresponding English and Simplified Chinese `meta.json` files.
Keep a fact in its owner document and link to it elsewhere. Record the command or snapshot
date for measurements.

| Output | Produced by | Commit |
| --- | --- | --- |
| `compatibility/api-index.json` | [API index refresh](../CONTRIBUTING.md#public-api-changes) | Yes, after review |
| `distribution/*/target/` and `.flattened-pom.xml` | Maven packaging and verification | No |
| `target/hello-zero.zip` | [Quick-start exporter](../scripts/quickstart.py) | No |
| `website/content/docs/` | Authored Markdown, MDX and navigation for both languages | Yes |
| `website/content/generated/` and `website/content/generated-assets/` | `pnpm sync` in `website/` | No |
| `website/out/` | `pnpm build` in `website/` | No |
