---
title: "Errors and API stability"
description: "The ZERO-* error model, aggregated validation and what experimental means for consumers."
---

When startup fails, start with the first code, its location and the underlying exception.
[The error catalog](../../development/error-codes.md) lists the trigger, recovery step and test for
each code. Check whether the entry is active or reserved.

## Reading a failure

A `ZeroException` carries an `ErrorCode`. A declaration failure can also carry several
`Diagnostic` entries. Its code is the first diagnostic's code when the list is nonempty.
`ZERO-1100` is a general declaration failure code. An example report for two invalid fields looks
like this.

```text
2 declaration error(s):
ZERO-2102 plugins/Shop/config.yml:shop.stock: expected 1..99, got 0
ZERO-2102 plugins/Shop/config.yml:shop.title: must not be empty
```

A plain plugin can add context while preserving the startup failure for the server.

```java
try {
    zero = builder.enable();
} catch (ZeroException failure) {
    getLogger().severe("Shop startup failed with " + failure.code().code());
    failure.diagnostics().forEach(d -> getLogger().severe(d.format()));
    throw failure;
}
```

Builder misuse can also throw standard Java exceptions. For instance, duplicate argument
parsers fail with `IllegalArgumentException` and calling `zero()` before activation fails with
`IllegalStateException`. Keep the original cause when reporting a failure.

## Where to look

| Code family | First check |
| --- | --- |
| `ZERO-1xxx` | Route shape, argument types, sender and permissions |
| `ZERO-2xxx` | YAML path, conversion, constraints and file permissions |
| `ZERO-3xxx` | Entity schema, directory lock, quarantined table and disk health |
| `ZERO-41xx` | Constructor graph, duplicate names, player cache field or schedule provider |
| `ZERO-42xx` | Signal ownership, thread, evaluation and disposal |
| `ZERO-5xxx` | Lifecycle state, global thread, catalog and server environment |

## Recovery depends on the operation

- **Startup.** Fix all diagnostics from the failed step, then restart. [Rollback](./lifecycle.md)
  releases previously registered resources.
- **Reload.** Inspect `ReloadReport.failures()` and catalog warnings. A model rejected during
  validation keeps its previous values. A failed `onReload()` hook sees values already installed.
- **Commands.** A handler exception logs `ZERO-1106` and sends an error receipt. Binding,
  permission and sender failures can produce a receipt without an execution error in the log.
- **Threading.** Move the affected operation to the [required thread](./runtime-and-threading.md).
  After shutdown, discard stale service references and let the next activation create new ones.

## Upgrading an experimental API

The [API index](https://github.com/UltiKits/Zero/blob/main/compatibility/api-index.json) records the status of each public type.
The [API reference](../../api-reference/index.mdx) groups those types by area and links to their source.
In 0.x the surface is experimental and minor releases may change signatures. A public type removal
requires a deprecation record and a changelog entry.

Before updating a dependency, read the [changelog](../../development/changelog.md) and
[deprecation ledger](../../development/deprecation.md), rebuild the plugin, and check its packaged JAR and
startup against the [supported server baseline](../advanced/compatibility.md). Pay particular
attention to the `ZeroPlugin` base class, the platform factories and any custom implementations
of the platform ports.
