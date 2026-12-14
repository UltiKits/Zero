---
title: "SPI 端口与适配器"
description: "按所需改动规模选择构建器扩展或平台端口实现，并检查线程与资源所有权。"
---

扩展可以只更改一项策略，例如玩家语言，也可以通过公共接口替换整个服务。请选用能实现目标的最小扩展点。

## 构建器扩展

请在调用 `enable()` 之前或 `ZeroPlugin.configure` 中注册以下扩展。

| 变更内容 | 注册方式 |
| --- | --- |
| 物品渲染 | `builder.itemRenderer(renderer)` |
| 配置标量转换 | `builder.converter(Type.class, converter)` |
| 自定义参数解析 | `builder.argument(Type.class, argumentType)` |
| 带名称的 Tab 补全建议 | `builder.suggestion("key", provider)` |
| 以秒为单位的冷却时间 | `builder.cooldown("key", supplier)` |
| 以 tick 为单位的周期或延迟 | `builder.scheduleTicks("key", zero -> ticks)` |
| 每位接收者的语言 | `builder.localeResolver(resolver)` |

例如，使用 `@Arg(value = "category", suggest = "shop.categories")` 的路由可以只推荐该发送者有权访问的分类。

```java
builder.suggestion("shop.categories", (sender, prefix) ->
        List.of("food", "tools", "blocks").stream()
                .filter(name -> sender.hasPermission("shop.category." + name))
                .filter(name -> name.regionMatches(true, 0, prefix, 0, prefix.length()))
                .toList());
```

处理器仍须对已绑定分类执行访问检查。建议只影响补全结果。若自定义物品渲染器需要读取查看者语言，请同时重写 `render(spec)` 和 `render(spec, viewer)`。默认的第二个重载会委派给第一个。

## 平台端口

[自定义平台](./custom-platform.md)为每个端口提供适配器。下表中的包名均相对于 `com.ultikits.zero`。

| 公共契约 | 包 | 职责 |
| --- | --- | --- |
| `Platform` | `api.entry` | 按需创建适配器并关闭平台资源。 |
| `RuntimeBackend` | `kernel.runtime.spi` | 调度任务、注册和注销监听器、提供全局线程检查与日志记录器。 |
| `TextBackend` | `kernel.text.spi` | 加载目录、解析语言回退并渲染文本。 |
| `ItemRenderer` | `api.item.spi` | 将 `ItemSpec` 渲染为 `ItemStack`，包括针对查看者的文本。 |
| `UiBackend` | `api.ui.spi` | 跟踪菜单会话、处理对话框并在关闭时释放 UI 注册。 |
| `DataStore` | `kernel.data` | 管理仓库、事务和持久化。 |
| `CommandInstaller` | `api.command.spi` | 验证和安装命令，并支持卸载。 |
| `ConfigBinder` | `api.config.spi` | 绑定模型，并在安装已验证值后完成初始绑定。 |
| `ListenerRegistrar` | `api.runtime.spi` | 为一个事件类型注册一个回调，并且只移除该次注册。 |

`Scheduler` 和 `SelectionService` 是由平台提供的服务。组合根负责创建 `SignalScope` 以及 `Zero.listener(...)` 背后的临时监听器注册表。[包结构图](../../development/repository-tree.md)列出这些契约对应的具体适配器。

## 集成方检查表

- 遵守每个方法的线程约定。将服务器状态的首次创建安排在全局线程，并考虑关闭后才到达的回调。
- 让资源归属于单个插件。端口定义了 `uninstallAll()`、`shutdown()` 或 `close()` 时，务必实现相应清理。对于任意渲染器或文本后端，Zero 没有通用关闭回调。额外资源应由所属平台释放。
- 使用公共接口作为测试边界。先直接测试渲染或转换，再用插件宿主执行激活和关闭测试，并覆盖激活失败。
- 使用面向使用方的已发布发行包。内部 Maven 模块和 `.internal` 包属于实现细节。

修改 Zero 自身的端口时，请查阅[贡献指南](../../development/contributing.md)和[架构规则](../../development/architecture-rules.md)。修改必需方法可能会破坏所有自定义实现。
