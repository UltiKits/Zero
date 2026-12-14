---
title: 首次运行故障排查
description: 分别检查 Maven 依赖、服务端加载、Zero 发现命令和玩家执行命令的过程。
---

先确定最后一个成功的步骤。Maven 解析 Zero、服务端加载插件、Zero 发现命令、玩家成功执行命令是四个不同的检查点。请使用干净的 Paper 测试目录验证 [HelloZero 教程](./first-plugin.md)。

## 构建无法解析 Zero

1. 在 Zero 仓库中运行 `./mvnw --version`。Java 版本应为 25。如果它与 `java -version` 不同，请检查 `JAVA_HOME` 和 IDE 的 Maven 运行器。
2. 对照插件 POM 中的版本与[仓库根 POM](https://github.com/UltiKits/Zero/blob/main/pom.xml)。检出版本的发行说明无法证明依赖仓库已经发布了该构件。
3. 本地构建时，在 Zero 仓库中运行 `./mvnw -B -ntp install`。使用相同的本地仓库和 Maven 设置重新构建插件。`package` 阶段只会将 JAR 留在模块输出目录中。
4. 如果 Maven 无法解析 `paper-api`，请检查 PaperMC 仓库和[示例 POM](./installation.md#package-zero-with-maven-shade)中使用的具体 API 版本。

## Paper 无法加载插件

检查**复制到服务端的 JAR 文件**。对于使用 Shade 打包的教程项目，请在解压后的 `hello-zero/` 目录运行：

```bash
jar tf target/hello-zero-1.0.0.jar
```

| 缺少的条目或现象 | 可能原因 | 下一步检查 |
| --- | --- | --- |
| `plugin.yml` | 复制了库 JAR 或 sources 压缩包 | 应部署插件 JAR。Zero 库自身没有插件描述文件。 |
| `com/example/hellozero/HelloZero.class` | 描述文件中的主类不同 | 核对 `main`、Java 包名和文件名，注意大小写。 |
| `com/example/libs/hellozero/zero/Zero.class` | Shade 没有打入 Zero，或复制了原始 JAR | 将 Zero 设为编译作用域，运行 `package`，部署不带 `original-` 前缀的 JAR。 |
| `NoSuchMethodError` 或意外的类转换异常 | 同时加载了不同版本的类 | 检查依赖树、插件描述文件和打包内容。使用唯一的发行包和一种加载方式。 |
| 服务端拒绝加载 Folia 插件 | 没有声明插件支持，或服务端 API 不兼容 | 声明支持前先检查[区域线程归属](../advanced/folia-and-regions.md)。教程面向 Paper。 |

使用 [Paper libraries](./installation.md#paper-libraries) 或[插件加载器](./installation.md#paper-plugin-loader)时，Zero 类应当不存在于插件 JAR 中。请检查服务端日志中更早出现的仓库解析错误。服务端有自己的仓库设置和缓存。

## Zero 已启动，但找不到命令

在日志中找到 `[UltiKits Zero] Scanned`。教程应报告一条命令和一条路由。类数量只统计扫描结果。即使日志显示 `Scanned 0 classes`，显式声明也可以注册命令。

- **没有摘要。** 查看首个异常及其原因中的所有诊断信息。确认插件继承了 `ZeroPlugin`，或向构建器显式传入 `Platform`。自定义平台可使用双参数构建器。
- **命令数量为零。** 检查插件 JAR 中是否有 `HelloCommand.class`。使用 `ZeroPlugin` 时，顶层 `@Command` 类应位于主类包内。使用 `JavaPlugin` 时，在 `enable()` 前调用 `.command(HelloCommand.class)` 或执行扫描。如果打包器会删除仅在运行时发现的类，请关闭最小化处理。
- **日志中存在路由。** 在控制台执行 `hello Alex`，或在游戏中执行 `/hello Alex`。检查发送者类型、权限和命令名冲突。`Player` 参数会限制发送者，除非将其标记为目标参数。更多内容见[命令指南](../guides/commands.md)。

## 聊天显示消息键或旧问候语

当前使用的消息目录是 `plugins/HelloZero/messages/en.yml`。确认文件存在于磁盘，嵌套键为 `hello.greeting`，占位符为 `<name>`。示例只在文件不存在时复制资源，所以重新构建 JAR 会保留管理员的修改。

修改数据目录中的文件并重启 HelloZero。提供自有重载命令的插件可以调用 `zero.reload()`。同时检查重载报告和日志。即使报告成功，仍可能出现目录警告 `ZERO-5004`。参阅[消息查询](../guides/messages.md)和[重载诊断](../guides/errors.md)。

## 提交问题时应包含的信息

记录准确的 Java 和服务端构建版本、Zero 版本或提交号、发行包、加载方式、第一个相关异常、诊断代码和最小复现。移除机密、玩家数据和私有路径。提交问题前，请搜索[错误码目录](../../development/error-codes.md)和[已有问题](https://github.com/UltiKits/Zero/issues)。
