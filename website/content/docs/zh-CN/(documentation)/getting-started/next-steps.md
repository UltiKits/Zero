---
title: 下一步
description: 从首个命令继续构建功能、检查运行要求，并准备部署插件。
---

当 `/hello Alex` 已经从[第一个插件](./first-plugin.md)发送问候语后，可以一次尝试一项改动。如果命令没有注册，请先查看[故障排查](./troubleshooting.md)。

## 扩展 HelloZero

| 改动 | 验证结果 | 指南 |
| --- | --- | --- |
| 为名字参数添加 `suggest = "players"` | Tab 补全会列出在线玩家。字符串参数仍然接受离线玩家名。 | [命令](../guides/commands.md) |
| 在服务端 `messages/` 目录添加第二种语言的消息目录 | 不同客户端语言的玩家会收到相同键对应的不同语言文本。 | [消息](../guides/messages.md) |
| 在经过验证的模型中保存设置 | 输入无效时会报告字段路径，并保留此前的值。 | [配置](../guides/configuration.md) |
| 玩家加入时延迟发送问候 | 调度操作运行时，应再次确认玩家仍在线。 | [调度](../guides/scheduling.md) |
| 保存偏好设置并在之后读取 | 停止并重启服务端，然后读取已存储的数据行。 | [数据](../guides/data.md) |

## 试用完整功能

- [Zero Plain](../cookbook/plain-plugin-sample.md) 保留普通 `JavaPlugin`，显式声明命令和配置，并在关闭时关闭 Zero。
- [Zero Demo](../cookbook/sample-plugin.md) 将已保存的家园、菜单、物品持久化、分页商店和控制台冒烟检查组合起来。可结合阅读[物品](../guides/items.md)以及[菜单与对话框](../guides/menus-and-dialogs.md)。
- [响应式状态](../guides/signals.md)展示如何派生和观察值。[选择](../guides/selection.md)解释实时服务器查询与快照之间的区别。

## 准备发布

检查[类加载方式](../core-concepts/platform-and-access-modes.md)和[线程要求](../core-concepts/runtime-and-threading.md)。只用计划发布的文件测试冷启动。检查正常关闭，再使用原有数据文件重启，并确认预期状态得到保留。

现有项目可继续阅读[渐进式接入](./progressive-adoption.md)或[从 UltiTools 迁移](../guides/migration-from-ultitools.md)。如果要为 Zero 本身贡献代码，请从[开发资料](../../development/index.md)和[贡献指南](../../development/contributing.md)开始。
