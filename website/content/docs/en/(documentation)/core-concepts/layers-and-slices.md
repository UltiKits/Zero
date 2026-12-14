---
title: "Layers and slices"
description: "Four layers, eight slices and the dependency direction every change must respect."
---

A **layer** constrains dependencies. A **slice** groups code by function, such as text or
configuration. For example, `Messages` is the API facade for the text slice and
`AdventureTextBackend` is its platform adapter. The facade depends on a kernel port so it can
use a different adapter without importing the implementation.

## Four layers, one direction

```text
bootstrap ──┬──▶ api ──▶ kernel
            └──────────▶ kernel
platform  ──┬──▶ api
            └──────────▶ kernel
```

Arrows show compile-time dependencies. At runtime the plugin supplies a `Platform` through the
API so bootstrap can create adapters without a compile-time dependency on their implementations.

| Layer | Contains | May import | May not |
| --- | --- | --- | --- |
| `kernel` | Pure contracts and mechanisms | Java and Adventure value types | `org.bukkit`, `io.papermc`, `com.mojang`, `net.minecraft` |
| `api` | Plugin-author contracts, ports, `Platform` | `kernel` | Any implementation module |
| `platform` | `data`, `bukkit`, `paper` adapters, including the Paper and Folia runtime backends | `api`, `kernel` (and lower platform modules) | `bootstrap` |
| `bootstrap` | `Zero`, `ZeroBuilder`, composition | `api` and `kernel` | Implementation modules in its compile classpath (test scope may use them) |

Bootstrap is the composition root. It wires lower-layer internals under the exception in
ADR-0006. Platform entry packages can also assemble lower-layer implementations under ADR-0014.
Ordinary code crosses slice boundaries through contracts.

The `distribution/paper` module packages the relevant modules into one self-contained JAR. The
`ZeroPlugin` base class and the `PaperPlatform` factory live in the `paper` platform module;
`FoliaPlatform` lives in `platform.folia`. The non-published `qa` module carries the repository
gates.

## The eight slices

| Slice | Contract package | What it owns |
| --- | --- | --- |
| `runtime` | `kernel.runtime`, `api.runtime` | Container, lifecycle, scheduling, diagnostics, selection, signals, errors |
| `command` | `kernel.command`, `api.command` | Declarations, route compilation, argument types, suggestions |
| `config` | `kernel.config`, `api.config.spi` | Typed YAML models, constraints, converters |
| `text` | `kernel.text`, `api.text` | `Text`, message catalogs, locale resolution |
| `item` | `api.item` | Immutable item specs, markers, encoding |
| `data` | `kernel.data` | Entities, repositories, queries, paging, transactions |
| `ui` | `api.ui` | Menus, pagination, dialogs, forms |
| `entry` | `api.entry`, root package | `Zero`, `ZeroBuilder`, `PlatformFactory` and the platform factories |

A slice may import another slice's root package, its `.spi` package and its declared subpackages such
as `.annotation`. The selection and signal APIs both belong to `runtime` (ADR-0017, ADR-0018).

## Eight modules, one artifact

| Directory | Layer | Published independently? |
| --- | --- | --- |
| `kernel` | kernel | no |
| `api` | api | no |
| `data` | platform | no |
| `bukkit` | platform | no |
| `paper` | platform | no |
| `bootstrap` | bootstrap | no |
| `qa` | gate | no |
| `distribution/paper` | distribution | **yes** — `UltiKits-Zero-Paper` |

Maven keeps implementation dependencies out of contract modules. `kernel` has no
`paper-api` on its classpath, `api` has no implementation module, and `bootstrap` has no
implementation module in its compile classpath (`ARCH-Z22`). The published POM declares no
third-party runtime dependency.

## Controlled platform types

The allowlist for public method and constructor signatures in `api` and `kernel` includes `Player`,
`CommandSender`, `ItemStack`, `Location`, `World`, `Entity`, `Material`, `NamespacedKey`, `Plugin`,
`DataComponentType`, `Component`, `Audience`, `EntityType` and `Chunk`. The list is enforced by
`PlatformTypeAllowlistTest`. Adding a type is an ADR-level decision (ADR-0003, extended by
ADR-0017).

The test checks raw parameter and return types, including nested types by their enclosing class.
It does not inspect every generic argument. Plugin code may use Bukkit types directly.

## Where this is enforced

- [Architecture rules](../../development/architecture-rules.md) — the inventory of checkers and status.
- [Repository tree](../../development/repository-tree.md) — the shipped package map and ports.
- [ADR-0001](../../development/adrs/0001-four-layers-and-eight-slices.md) and
  [ADR-0013](../../development/adrs/0013-ten-modules-three-artifacts.md) — the decisions behind the
  topology.
- [Build and gates](../../development/build-and-gates.md) — the invariants every change must satisfy.
