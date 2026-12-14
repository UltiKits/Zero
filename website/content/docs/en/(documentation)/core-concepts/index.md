---
title: "Core concepts"
description: "Understand discovery, lifecycle, ownership and the thread requirements of each service."
---

A plugin owns one `Zero` instance. It declares classes at startup, uses services during play and
closes the instance on disable. Start with the decision you are making.

| Question | Read |
| --- | --- |
| What does Zero register, and what happens if startup fails? | [Lifecycle and rollback](./lifecycle.md) |
| Why does my constructor receive no configuration or several implementations? | [Components and injection](./dependency-injection.md) |
| What can I read from a worker thread? | [Runtime and threading](./runtime-and-threading.md) |
| Which dependency and plugin entry go together? | [Platform model and access modes](./platform-and-access-modes.md) |
| How do I interpret an error or plan an upgrade? | [Errors and API stability](./errors-and-api-stability.md) |
| Where does a change belong in the codebase? | [Layers and slices](./layers-and-slices.md) |

For a working plugin, start with [progressive adoption](../getting-started/progressive-adoption.md).
The [compatibility policy](../advanced/compatibility.md) defines the supported behavior.
Contributors can check the [repository guide](../../development/build-and-gates.md), [architecture rules](../../development/architecture-rules.md)
and [decision records](../../development/adrs/index.md) for the constraints behind it.
