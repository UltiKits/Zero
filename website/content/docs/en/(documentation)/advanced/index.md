---
title: "Advanced"
description: "What this section covers and which canonical document owns each fact."
---

Start with a specific integration or operational question.

| Goal | Read |
| --- | --- |
| Extend one parser, converter, renderer or backend | [SPI ports and adapters](./spi-and-adapters.md) |
| Wrap the default platform or test a factory | [Custom platforms](./custom-platform.md) |
| Separate Folia global work from region-owned operations | [Folia and region scheduling](./folia-and-regions.md) |
| Check supported versions, upgrades and reload behavior | [Compatibility policy](./compatibility.md) |
| Estimate activation cost or choose a storage strategy | [Performance and capacity](./performance-and-capacity.md) |

Use the [public contracts](../../api-reference/index.mdx) even when replacing an adapter.
Implementation packages ending in `.internal` can change between releases. If you are changing
Zero itself, consult the [architecture rules](../../development/architecture-rules.md) and
[decision records](../../development/adrs/index.md).
