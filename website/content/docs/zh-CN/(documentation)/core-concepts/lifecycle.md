---
title: "生命周期与回滚"
description: "掌握 Zero 启动、组件安装、失败回滚、关闭顺序和运行时重载的行为。"
---

声明类之前，先确定由谁关闭实例。`ZeroPlugin` 会自行处理启动和关闭。若使用普通 `JavaPlugin`，请将 `enable()` 返回的实例保存在字段中，并在 `onDisable()` 里关闭。两种路径使用相同的运行时。

## 启动顺序

```text
创建平台 → 配置构建器 → enable()
    发现并检查声明
    准备容器和服务
    绑定已声明的配置
    创建组件并注册玩家缓存清理
    创建并安装命令
    注册监听器和定时任务
    标记为运行中
仅 ZeroPlugin → onZeroEnabled(zero)
```

1. **选择平台。** `ZeroPlugin.platform()` 默认返回 `PaperPlatform.create(plugin)`，由它选择 Paper 或 Folia 运行时后端。普通 `JavaPlugin` 将平台传入 `Zero.builder(plugin, platform)`；单参数构建器会解析插件实现的 `PlatformFactory`。
2. **声明类。** `ZeroPlugin` 会在调用 `configure(builder)` 前添加插件描述文件中主类所在的包。普通构建器默认不扫描。显式声明与扫描结果按类名合并。即使启动失败，构建器也只能使用一次。
3. **发现。** Zero 会检查类结构，但不会运行类初始化器。对于只有显式声明的插件，日志中的 `Scanned 0 classes` 可能是正常结果。请分别查看组件、配置、命令和路由数量。
4. **绑定并创建对象。** Zero 会注册宿主、调度器和服务提供器，然后创建已声明的模型、绑定文件并调用 `onBound()`。配置自身的 `@PostConstruct` 会在绑定**之前**运行。需要读取文件值的逻辑应放在 `onBound()`。注入配置模型的组件会收到已绑定的对象。
5. **安装。** 组件创建后，Zero 会检查玩家缓存、构建命令实例、验证路由、安装命令，并注册监听器和定时任务。即使命令构造器只请求日志记录器，命令仍需要消息目录。

首次注入或访问某个服务时，可能在启动阶段或稍后初始化该服务。例如，`zero.config(ExtraConfig.class)` 可以在插件运行期间绑定未声明的模型。该模型会参与后续重载。如果启动构造器需要它，应预先声明。按需绑定失败的模型不会加入重载集合。容器仍会管理已创建的模型，并可在关闭时调用其 `@PreDestroy`。

## 回滚

构建器参数错误可能立即出现。发现、绑定和命令编译阶段可以分别汇总该阶段的错误。构造器失败则可能导致激活在检查下一阶段前停止。请查看[全部诊断](./errors-and-api-stability.md)，修复问题后重启。

运行时激活期间失败时，会执行关闭流程以清理已取得的资源。`ZeroPlugin` 的 `onZeroEnabled` 抛出异常时，也会关闭新建的实例。回滚会移除已注册资源并释放打开的数据目录锁。已经写入的文件，以及构造器或回调产生的副作用可能仍然存在。外部注册应配套清理逻辑，并确保清理能处理部分初始化的情况。

## 关闭

`ZeroPlugin.onEnable` 和 `onDisable` 是 final 方法。请在两个钩子中使用传入的实例。执行 `onZeroDisabled` 时，插件已清除供 `zero()` 使用的字段。

```java
@Override
protected void onZeroEnabled(Zero zero) {
    zero.logger().info("Shop is ready");
}

@Override
protected void onZeroDisabled(Zero zero) {
    zero.logger().info("Closing the shop");
}
```

禁用钩子会在关闭之前运行。即使钩子抛出异常，基类仍会调用关闭流程。普通 [JavaPlugin](/docs/cookbook/plain-plugin-sample) 需要自行实现关闭。

```java
@Override
public void onDisable() {
    if (zero != null) {
        zero.close();
        zero = null;
    }
}
```

请在全局线程调用 `Zero.close()`。该操作可重复调用。资源清理顺序会影响行为。

| 步骤 | 影响 |
| --- | --- |
| 注册记录 | 按注册顺序的逆序取消注解定时任务、注销监听器、卸载命令、移除玩家缓存清理，并关闭 UI 会话。 |
| 容器 | 按创建顺序的逆序调用 `@PreDestroy`。此时 UI 已关闭，现有信号和数据存储仍可用。 |
| 信号 | 释放子作用域和根图。 |
| 数据 | 同步写入已打开的数据表并释放目录锁。 |
| 平台 | 关闭调度器，并取消通过其外观创建的剩余任务。 |

关闭期间不要启动新工作。首次创建数据存储、UI、信号作用域或配置会被拒绝。关闭后通过 `Zero` 访问服务会失败并报告 `ZERO-5002`。

## 重载

```java
ReloadReport report = zero.reload();
report.failures().forEach(diagnostic -> zero.logger().warning(diagnostic.format()));
```

请在全局线程运行重载。Zero 会重载消息目录，尝试重载每项已绑定配置，并重启时间由提供器控制的定时任务。每个模型独立处理。无效输入会保留旧值；若 `onReload()` 抛出异常，新值已经安装。提供器解析失败时，原有定时任务会继续运行。即使报告成功，也要检查服务器日志中的消息目录警告。

重载会保留组件、命令路由和已打开的数据表。重新启动服务器以加载新的插件构建。[兼容性策略](../advanced/compatibility.md)包含完整约定。
