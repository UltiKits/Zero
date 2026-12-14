---
title: "进阶主题"
description: "按集成、扩展、Folia 安全和运行成本查找相关指南。"
---

从具体的集成或运维问题开始阅读。

| 目标 | 阅读 |
| --- | --- |
| 扩展单个解析器、转换器、渲染器或后端 | [SPI 端口与适配器](./spi-and-adapters.md) |
| 包装默认平台或测试工厂 | [自定义平台](./custom-platform.md) |
| 区分 Folia 全局工作和区域所有权操作 | [Folia 与区域调度](./folia-and-regions.md) |
| 检查支持的版本、升级和重载行为 | [兼容性策略](./compatibility.md) |
| 估算激活成本或选择存储方案 | [性能与容量](./performance-and-capacity.md) |

即使要替换适配器，也请遵守[公共契约](../../api-reference/index.mdx)。以 `.internal` 结尾的实现包可能在版本间变更。如果你在修改 Zero 本身，请查阅[架构规则](../../development/architecture-rules.md)和[决策记录](/docs/development/adrs)。
