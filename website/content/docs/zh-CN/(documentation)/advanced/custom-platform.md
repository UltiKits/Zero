---
title: "自定义平台"
description: "实现 Platform 以检查适配器创建、替换后端或为测试提供替代对象。"
---

插件可以提供自己的 `Platform`，用于记录适配器创建、委派给其他存储，或替换为测试替身。如果要实现的定制适用于现有的[构建器扩展](./spi-and-adapters.md)，请使用该扩展并保留已发布的平台。

## 选择提供平台的位置

- **受管理的生命周期。** 重写 `ZeroPlugin.platform()` 以返回自定义平台。默认 `platform()` 返回 `PaperPlatform.create(this)`。普通 `JavaPlugin` 可实现 `PlatformFactory.create()` 并继续使用 `Zero.builder(plugin)`。
- **手动生命周期。** 将平台传入 `Zero.builder(plugin, platform)`，或在插件实现工厂后使用 `Zero.builder(plugin)`。保留返回的实例，并在 `onDisable()` 中关闭。
- **带自定义调度的 Paper。** `PaperPlatform.create(plugin, runtimeBackend)` 会保留 Paper 适配器，并将调度器绑定到指定运行时后端。

宿主仍然是 Bukkit `JavaPlugin`。单独自定义平台无法将插件移植到其他服务器 API。每个插件实例都应创建独立平台，并由 Zero 负责关闭。

## 包装已发布的平台

仓库包含一个[完整的转发实现](https://github.com/UltiKits/Zero/blob/main/paper/src/test/java/com/ultikits/zero/testfixtures/progressive/CountingPlatform.java)。它会委派给真实平台，同时统计调用次数，适用于验证可选功能是否保持未启用状态。将该包装器复制到插件中后，可按以下方式在 Paper 插件里安装。

```java
public final class MyPlugin extends ZeroPlugin {
    private CountingPlatform platform;

    @Override
    protected Platform platform() {
        platform = new CountingPlatform(PaperPlatform.create(this));
        return platform;
    }

    @Override
    protected void onZeroEnabled(Zero zero) {
        zero.logger().info("Store opens during activation: " + platform.dataStore.get());
    }
}
```

`CountingPlatform` 是测试夹具。请将此模式复制到自己的插件或测试中。导入 `com.ultikits.zero.api.entry` 中的 [Platform 接口](https://github.com/UltiKits/Zero/blob/main/api/src/main/java/com/ultikits/zero/api/entry/Platform.java)。务必将 `close()` 转发给委托对象，确保已发布的调度器可以取消任务。

## 工厂调用时机

| 方法 | 首次调用时机 | 重要事项 |
| --- | --- | --- |
| `runtime()`、`scheduler()` | 创建运行时期间 | 使用一致的全局线程检查和任务所有权模型。 |
| `execution()` | 注入或首次访问 `zero.executors()` 时 | 返回上下文执行服务；运行时持有它，并通过 `Platform.close()` 取消其任务。 |
| `config(converters)` | 声明配置或之后按需绑定时 | 工厂可能被多次调用。 |
| `commands(messages, argumentTypes, suggestions, cooldownProviders)` | 安装命令时 | 转发所有提供器映射。安装命令需要消息门面。 |
| `playerCacheCleanup(purge)` | 至少存在一个有效缓存字段时 | 返回供 Zero 注册的监听器。 |
| `listenerRegistrar()` | 首次调用 `zero.listener(...)` 时 | 返回按事件注册的端口；临时监听器由运行时持有，并在关闭时移除。 |
| `text()`、`items(messages, marker)`、`selection()`、`execution()` | 注入或首次访问时 | 可能在调用线程初始化。配置好的渲染器会绕过 `items`。 |
| `ui(messages, itemRenderer)` | 注入或首次访问 UI 时 | 在全局线程运行。UI 后端拥有自己的监听器。 |
| `dataStore(directory, logger, flushTimeout)` | 注入或首次访问存储时 | 在全局线程运行。请转发目录和超时配置。 |

Zero 自行通过运行时的线程检查创建根信号作用域和临时监听器注册表。关闭时会先关闭 UI、托管组件、信号，注销仍在注册状态的临时监听器，然后关闭已初始化的数据存储，最后调用 `Platform.close()`。关闭方法应可重复调用，并能处理只创建了部分端口的情况。

## 测试适配器

激活测试可使用 MockBukkit 等插件宿主。仓库的[渐进式接入测试](https://github.com/UltiKits/Zero/blob/main/bootstrap/src/test/java/com/ultikits/zero/bootstrap/ProgressiveAdoptionTest.java)覆盖了以下检查。

1. 启用空构建器，验证 UI 和数据等可选工厂调用次数为零。
2. 连续访问同一服务两次，验证复用同一实例。
3. 在工作线程执行仅限全局线程的首次访问，验证 UI 或数据操作会得到 `ZERO-5001`。
4. 在数据存储打开后触发声明失败，确认另一个实例可以取得该目录。
5. 连续关闭两次，确认委托对象只关闭一次，且任务句柄已取消。

背景信息请参阅 [ADR-0014](../../development/adrs/0014-platform-spi-and-explicit-injection.md)、[ADR-0015](../../development/adrs/0015-platform-entry-interfaces.md) 和 [ADR-0019](../../development/adrs/0019-progressive-adoption.md)。
