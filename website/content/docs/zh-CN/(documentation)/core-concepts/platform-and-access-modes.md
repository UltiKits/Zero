---
title: "平台模型与加载方式"
description: "使用唯一的发行包和 Platform SPI，选择一种将 Zero 提供给插件的方式。"
---

使用唯一的已发布发行包，再决定服务器如何加载它。插件生命周期与该选择相互独立。

## 选择入口

| 目标平台 | `com.ultikits` 下的 Maven 构件 | 主类 |
| --- | --- | --- |
| Paper 与 Folia，共用一个插件 JAR | `UltiKits-Zero-Paper` | `com.ultikits.zero.platform.paper.ZeroPlugin` |

`UltiKits-Zero-Paper` 会探测 `io.papermc.paper.threadedregions.RegionizedServer` 来选择运行时后端。若目标包含 Folia，请在插件描述文件声明支持前，先检查[Folia 区域所有权](../advanced/folia-and-regions.md)。

`ZeroPlugin` 会自行声明平台：`platform()` 默认返回 `PaperPlatform.create(this)`。主类只需一个声明即可采用完整生命周期管理。

```java
public final class MyPlugin extends ZeroPlugin {}
```

普通 `JavaPlugin` 调用 `Zero.builder(this, PaperPlatform.create(this))`，并负责自己的[激活与清理](./lifecycle.md)；也可以实现 `PlatformFactory` 以继续使用单参数 `Zero.builder(this)`。两种方式都会为单个插件实例解析一个 `Platform`。自定义实现可将任意 `Platform` 传入 `Zero.builder(this, platform)`，或重写 `ZeroPlugin.platform()`。[自定义平台指南](../advanced/custom-platform.md)说明了工厂调用和清理约定。

## 选择一种部署方式

| 使用场景 | 构建方式 | 运行方式 |
| --- | --- | --- |
| 离线或自包含部署 | 以 Zero 为编译依赖，将其 Shade 并重定位 | 从插件 JAR 中加载私有副本 |
| Paper 为 Bukkit 描述文件解析 libraries | 以 `provided` 编译 | 在 `plugin.yml` 的 `libraries` 字段添加相同坐标和版本 |
| Paper 插件已使用加载器 | 以 `provided` 编译 | 在 `paper-plugin.yml` 中注册 `PluginLoader` 来解析构件 |

[快速开始](../getting-started/installation.md)提供完整构建和加载器示例。使用 `libraries` 时，可在描述文件中添加以下构件坐标。

```yaml
libraries:
  - com.ultikits:UltiKits-Zero-Paper:0.9.0
```

运行时解析器需要从干净缓存中访问确切的已发布构件。在开发机上执行本地 Maven 安装不会填充服务器缓存。解析失败甚至会阻止 `onEnable` 执行。

## 让 Zero 保持为插件私有依赖

使用 Shade 时，仅将 Zero 的包重定位到唯一命名空间。Paper、Adventure 和其他服务器类型应继续使用服务器类路径中的副本。

```xml
<relocation>
  <pattern>com.ultikits.zero</pattern>
  <shadedPattern>com.example.myplugin.libs.zero</shadedPattern>
</relocation>
```

使用 `jar tf path/to/plugin.jar` 验证部署。对于 Shade 示例，应能找到 `com/example/myplugin/libs/zero/Zero.class`，并确认原始包不存在。基于加载器部署时，插件 JAR 中不应包含任何一份 Zero。跨插件 API 不要暴露 Zero 对象。不同类加载器可能会加载同名但不兼容的类。

完整支持边界请参阅[兼容性策略](../advanced/compatibility.md)，平台差异请参阅[适配器清单](../../development/repository-tree.md)。
