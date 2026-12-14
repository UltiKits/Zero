---
title: "核心概念"
description: "了解 Zero 实例、启动声明、服务生命周期、代码分层与线程约定。"
---

每个插件拥有一个 `Zero` 实例。插件在启动时声明类，在运行期间使用服务，并在禁用时关闭实例。请根据你正在解决的问题选择阅读主题。

| 问题 | 阅读 |
| --- | --- |
| Zero 会注册什么？启动失败时会发生什么？ | [生命周期与回滚](./lifecycle.md) |
| 为什么构造器没有收到配置，或收到多个实现？ | [组件与依赖注入](./dependency-injection.md) |
| 工作线程可以读取什么？ | [运行时与线程模型](./runtime-and-threading.md) |
| 依赖项和插件入口应该如何搭配？ | [平台模型与加载方式](./platform-and-access-modes.md) |
| 如何理解错误或规划升级？ | [错误与 API 稳定性](./errors-and-api-stability.md) |
| 一项代码更改应该放在哪个模块？ | [分层与功能切片](./layers-and-slices.md) |

要了解一个可运行的插件，请从[渐进式接入](../getting-started/progressive-adoption.md)开始。
[兼容性策略](../advanced/compatibility.md)说明了受支持的行为。
贡献者可以查看[仓库指南](../../development/build-and-gates.md)、
[架构规则](../../development/architecture-rules.md)和
[决策记录](/docs/development/adrs)，了解这些约束的由来。
