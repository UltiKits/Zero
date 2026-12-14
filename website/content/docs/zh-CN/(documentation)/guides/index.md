---
title: "开发指南"
description: "按任务查阅 Zero 的功能指南、代码示例和 API 参考。"
---

按要完成的任务选择指南。新项目可从[安装 Zero](../getting-started/installation.md)和[创建第一个插件](../getting-started/first-plugin.md)开始。如果现有插件继承了 `JavaPlugin`，请先看[渐进式接入](../getting-started/progressive-adoption.md)。

## 开发商店功能

本组指南使用虚构的 UltiShop 插件举例。示例聚焦单项功能，定价和发货等业务规则由你的服务实现。包含完整导入、构建配置和插件资源的项目，请看[示例插件](../cookbook/sample-plugin.md)。

| 任务 | 指南 | API |
| --- | --- | --- |
| 添加 `/shop` 路由、权限、补全和频率限制 | [命令](./commands.md) | [注解与解析器](../../api-reference/commands.mdx) |
| 校验 YAML 并应用管理员修改 | [配置](./configuration.md) | [ConfigModel](../../api-reference/configuration.mdx) |
| 翻译收据、标题和物品名称 | [消息](./messages.md) | [Messages 与 Text](../../api-reference/messages.mdx) |
| 保存订单并同时扣除余额 | [数据](./data.md) | [Repository 与 Query](../../api-reference/data.mdx) |
| 渲染图标并持久化物品 | [物品](./items.md) | [ItemSpec 与 Items](../../api-reference/items.mdx) |
| 展示菜单、翻页和收集输入 | [菜单与对话框](./menus-and-dialogs.md) | [UiService](../../api-reference/ui.mdx) |
| 执行补货计时任务并在玩家离开时清理状态 | [调度与监听器](./scheduling.md) | [运行时](../../api-reference/runtime.mdx) |
| 等待玩家的下一次点击 | [调度与监听器](./scheduling.md) | [ZeroListener](../../api-reference/runtime.mdx) |
| 库存变化时刷新已打开的菜单 | [响应式状态](./signals.md) | [SignalScope](../../api-reference/signals.mdx) |
| 在范围内广播或查找玩家 | [选择查询](./selection.md) | [SelectionService](../../api-reference/selection.mdx) |

## 将示例接入插件

- 使用 `ZeroPlugin` 时，把声明类放在 `plugin.yml` 主类所在包或子包中。需要额外包、转换器或 provider 时，在 `configure(ZeroBuilder)` 中添加。
- 手动管理生命周期时，在 `enable()` 前用 `builder.command(...)`、`builder.component(...)` 或 `builder.config(...)` 注册示例类。普通 builder 默认不会扫描包。返回的实例应在 `onDisable()` 中关闭。
- 通过构造器注入服务。可注入类型见[依赖注入](../core-concepts/dependency-injection.md)。命令注解 `kernel.command.annotation.Arg` 和消息占位符 `kernel.text.Arg` 同名，同一类中同时使用时需写出完整包名。
- 涉及玩家、背包和世界的示例以 Paper 为前提。在区域化服务端使用前，请阅读[Folia 与区域调度](../advanced/folia-and-regions.md)。

## 故障排查与迁移

遇到激活错误或意外的重载结果时，先看[错误处理](./errors.md)，再到[错误代码目录](../../development/error-codes.md)查找具体代码。迁移 UltiTools 模块请看[迁移指南](./migration-from-ultitools.md)。
