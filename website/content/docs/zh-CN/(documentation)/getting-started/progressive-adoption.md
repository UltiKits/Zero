---
title: 渐进式接入
description: 保留现有 JavaPlugin 生命周期，逐步引入命令、配置、组件和自动发现。
---

现有插件可以先从一条命令开始。保留当前主类，并明确选择要由 Zero 创建的对象。之后可以切换到包扫描，无需改写已有声明。

| 需求 | 接入方式 | 由谁关闭 |
| --- | --- | --- |
| 只使用 `Text`、`Ticks`、`Query` 或 `ItemSpec` 等值对象 | 直接调用工厂方法 | 不需要 Zero 实例 |
| 按需使用服务 | `Zero.builder(this, PaperPlatform.create(this)).enable()` | 你的 `JavaPlugin` |
| 指定类 | `.command(...)`、`.component(...)`、`.config(...)` | 你的 `JavaPlugin` 关闭 Zero，Zero 再关闭它管理的对象 |
| 扫描整个包 | `.scan("com.example.hellozero")` | 你的 `JavaPlugin` |
| 自动启用、包扫描与关闭 | `extends ZeroPlugin` | `ZeroPlugin` |

## 直接使用值对象

这些值不需要容器或包扫描即可创建。下面的构建器返回一个 `ItemSpec`。需要 `ItemStack` 时，再在对应的服务端线程上渲染。

```java
ItemSpec icon = Items.builder(Material.DIAMOND)
        .name(Text.plain("Diamond"))
        .lore(Text.plain("Shiny"))
        .build();
Ticks delay = Ticks.of(20);
```

独立的 `SignalScope.create(...)` 也适用于测试或嵌入场景，但它会持有资源。需要提供线程检查和失败处理器，并由你负责关闭作用域。在运行中的 Zero 插件里，可以通过 `zero.signals()` 获取由实例管理的根作用域。

## 在普通 JavaPlugin 中试用一条命令

先准备[HelloZero 文件](./first-plugin.md)，包括插件描述文件、`messages/en.yml` 和 `HelloCommand.java`。然后只替换 `HelloZero.java`。现有插件可将这些步骤合并到原有回调中，并保留自己的描述文件与类名。

```java
package com.example.hellozero;

import com.ultikits.zero.Zero;
import com.ultikits.zero.platform.paper.PaperPlatform;
import java.io.File;
import org.bukkit.plugin.java.JavaPlugin;

public final class HelloZero extends JavaPlugin {
    private Zero zero;

    @Override
    public void onEnable() {
        String path = "messages/en.yml";
        if (!new File(getDataFolder(), path).exists()) {
            saveResource(path, false);
        }
        zero = Zero.builder(this, PaperPlatform.create(this)).command(HelloCommand.class).enable();
    }

    @Override
    public void onDisable() {
        Zero current = zero;
        zero = null;
        if (current != null) {
            current.close();
        }
    }
}
```

重新构建并重启。启用摘要应显示 `Scanned 0 classes` 和一条命令。执行 `/hello Alex`，回复应与第一个插件相同。试用新处理器前，请从插件描述文件和手动命令映射中移除旧的 `hello` 注册。

如果只需要服务，可以省略 `.command(HelloCommand.class)`。空的构建器也是有效的。例如，`zero.messages()` 会加载消息目录，但不会打开 JSON 存储。

双参数构建器会显式传入平台；`PaperPlatform.create(this)` 会选择 Paper 或 Folia 运行时后端。普通 `JavaPlugin` 也可以实现 `PlatformFactory`，在 `create()` 中返回 `PaperPlatform.create(this)`，从而继续使用单参数 `Zero.builder(this)`。`PlatformFactory` 现在只是自定义平台的扩展点。

## 扩展声明

[Zero Plain 示例](../cookbook/plain-plugin-sample.md)同时使用配置模型和命令。调用顺序不会决定初始化顺序。

```java
zero = Zero.builder(this, PaperPlatform.create(this))
        .command(GreetCommand.class)
        .config(PlainConfig.class)
        .enable();
```

- `.config(...)` 声明一个继承 `ConfigModel` 的 `@ConfigFile` 类。启用期间会先绑定配置，再实例化依赖它的组件和命令。
- `.component(...)` 声明一个 `@Component` 或 `@Service`。Zero 会处理依赖注入、生命周期钩子、监听器注册、`@Scheduled` 方法和 `@PlayerCache` 清理。
- `.command(...)` 声明一个 `@Command`。Zero 会创建该类并安装命令路由。

缺少注解时，构建器调用会抛出 `IllegalArgumentException`。嵌套类或重复路由等无效结构会在启用期间失败。请读取诊断列表并修正声明后再重启。一个构建器只能启用一次。

## 保留自己的生命周期并扫描包

在上面的普通 `HelloZero` 主类中，只替换构建器这一行。

```java
zero = Zero.builder(this, PaperPlatform.create(this)).scan("com.example.hellozero").enable();
```

扫描会读取插件 JAR 中匹配的顶层类，包括子包。其他依赖 JAR 和服务端类路径不在扫描范围内。选定前缀之外的类继续使用显式声明。一个类同时通过两种方式声明时只会安装一次。

重新构建，再次检查 `/hello Alex`。扫描类的数量会变化，但命令仍只注册一次。由你管理生命周期时，请保留 `onDisable()`。

## 让 ZeroPlugin 管理生命周期

如果希望 Zero 管理启用与关闭，请使用[原始 HelloZero 主类](./first-plugin.md)。`ZeroPlugin` 位于 `com.ultikits.zero.platform.paper`，请从该包导入。基类会将插件描述文件指定的主类包作为默认扫描前缀。`configure(ZeroBuilder)` 中附加的前缀和声明会与默认扫描合并。

| 现有代码 | 迁移位置 |
| --- | --- |
| 构建前提取消息目录，添加转换器或提供器 | `configure(ZeroBuilder)` |
| 需要运行中实例的工作 | `onZeroEnabled(Zero)` |
| 服务仍可用时执行插件专属清理 | 使用参数的 `onZeroDisabled(Zero)` |
| 手动调用 `enable()`、赋值实例字段和调用 `close()` | 切换到 `ZeroPlugin` 时移除。基类拥有这两个 final 生命周期方法。 |

## 在正确的线程上初始化服务

服务可以通过访问器或依赖注入创建。相关服务也可能同时初始化。例如，默认 UI 会请求物品渲染器和消息目录。

| 操作 | 线程要求 |
| --- | --- |
| 启用、重载、关闭、首次访问 UI、首次访问数据存储（包括 `zero.data(...)`） | 服务端全局线程。首次在其他线程访问 UI 或存储会触发 `ZERO-5001`。 |
| 使用 `zero.config(Type.class)` 绑定未发现的模型 | 服务端全局线程。模型随后参与 `zero.reload()`。在启用前声明构造函数依赖。 |
| 获取 `messages()`、`items()`、`selection()` 或 `signals()` | 调用线程可以初始化服务。返回对象的每个方法仍有各自的线程要求。 |
| 求值实时选择或写入 signal | 服务端全局线程，即使服务已经初始化也是如此。 |

关闭过程中不要创建新的可关闭服务。关闭开始后再延迟初始化可能触发 `ZERO-5002`。参阅[生命周期与回滚](../core-concepts/lifecycle.md)、[运行时与线程模型](../core-concepts/runtime-and-threading.md)以及[兼容性](../advanced/compatibility.md)。
