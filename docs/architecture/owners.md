# Slice owners and review routing

Status: active. Baseline: `0.9.0`. Owner: maintainer. Review: quarterly and on any owner change.

A slice is a unit of **change ownership**, not a module. One slice may have code in several layers,
and every slice keeps its contract packages separate from its `.internal` packages.

## Owners

Owners are currently role-based: the maintainers of the UltiKits organisation fill every role. A named
individual replaces a role by changing this table in a pull request; an owner post may not stay empty.

| Slice | Owner | Responsible for | Changes that must be reviewed |
| --- | --- | --- | --- |
| `runtime` | runtime owner | Container, lifecycle phases, registration ledger, scheduling, execution contexts, temporary listeners, selection queries, signal graph, diagnostics | Phase order, close semantics, static state, execution-context and region/entity ownership semantics, temporary-listener registration and cleanup, selection ordering and thread checks, signal threading and disposal order, registration paths |
| `command` | command owner | Annotations, route compilation, argument types, permissions, completion, cooldowns | Argument type table, error codes, register/unregister semantics |
| `config` | config owner | Typed configuration, constraints, YAML writes, reload | Comment preservation, unknown-key preservation, validation |
| `text` | text owner | Text values, catalogs, locale chain, placeholder safety | Missing-key semantics, injection defence, catalog format |
| `item` | item owner | `ItemSpec`, persistent markers, data components, encode/decode | Item identity, marker stability, quantity/meta rules |
| `data` | data owner | Entities, queries, JSON store, transactions, concurrency | Schema semantics, atomicity, capacity limits, flush |
| `ui` | ui owner | Menus, dialogs, sessions, click policy | Click cancellation, session close, player-quit cleanup |
| `entry` | maintainer / architecture owner | Entry points, `Platform` SPI, composition root, module topology, platform entries, published artifacts | Public entry/`Platform` signatures, module graph, flattened POMs, artifact isolation, release gate |

## Review routing

- One slice, no public API change: that slice owner plus one reviewer.
- Cross-slice: every involved slice owner; the architecture owner decides the boundary.
- Public API change: API owner plus maintainer.
- Structure change (layer, slice, module, package topology): ADR plus architecture owner plus maintainer.
- Release: release owner confirms the API index, migration table, changelog, javadoc and the
  self-contained POM.

## Quarterly review

The quarterly review checks owner coverage, rule violations and trends, the debt ledger, the public
type budget, JAR size and startup budgets. An owner vacancy does not block a merge, but it must be
recorded in `debt.md` with an expiry; it may not be carried by "nobody" indefinitely.
