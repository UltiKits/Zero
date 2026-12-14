---
title: 环境要求
description: 确认 JDK、Maven、Paper API、加载方式和 Folia 线程要求。
---

使用 JDK 25 编译插件，并使用 Java 25 运行测试服务端。请分别检查 Maven、终端或 IDE 实际选择的 JVM。

```bash
java -version
javac -version
mvn --version
```

Zero 仓库包含 Maven Wrapper。在仓库根目录运行 `./mvnw --version`，Windows 上运行 `mvnw.cmd --version`。如果 Maven 使用了其他 JDK，请将 `JAVA_HOME` 指向 JDK 25，并将对应的 `bin` 目录放在 `PATH` 前面。如果 IDE 的 Maven 运行器或服务端启动脚本仍使用其他版本，也要一并检查。

## 服务端与构建要求

| 项目 | 示例使用的版本或配置 |
| --- | --- |
| 服务端 API | Paper `26.3.build.258-stable`，或提供相同 Paper API 的 Folia 构建 |
| 插件描述文件 | 示例中使用 `api-version: '1.21'`。仅设置此值并不代表支持其他服务端版本。 |
| 依赖 | 服务端提供 Paper 与 Adventure。Maven 中的 `paper-api` 应使用 `provided` 作用域。 |
| 构建工具 | 仓库通过 Wrapper 固定使用 Maven 3.9.11。消费项目也可以使用自己的 Maven 安装。 |
| 网络 | 首次构建需要下载依赖，包括从 PaperMC 仓库下载 Paper API。服务端下载内容取决于加载方式。 |

[兼容性政策](../advanced/compatibility.md)定义了准确的支持范围。Spigot 和仅提供 Bukkit API 的服务端不在支持范围内。Zero 的公共 API 在 `0.x` 期间处于实验阶段。切换版本时请查看[发行说明](../../development/releases/index.md)。

## 选择部署方式

1. **发行包。** Paper 和 Folia 都使用 `UltiKits-Zero-Paper`，运行时后端会在启动时自动选择。[安装指南](./installation.md)会说明该发行包与对应的 Java 入口。
2. **加载方式。** 对于自包含插件或本地构建版本，可以使用 Shade。远程仓库依赖则需要 Paper 的 `libraries` 或自定义 `PluginLoader`。构建版本和服务端加载版本应保持一致。
3. **Folia。** 启用 `folia-supported` 前，请阅读 [Folia 与区域线程](../advanced/folia-and-regions.md)。全局调度器无法保证访问任意实体或区块都是安全的。动手示例以 Paper 为目标。

## 从源码构建

将当前仓库作为依赖来源时，在仓库根目录运行 `./mvnw -B -ntp install`。Maven 会执行验证，并将构建产物安装到插件构建使用的本地仓库。仅运行 `verify` 会把产物留在各模块的输出目录。若要修改 Zero 本身，请参阅[构建与检查](../../development/build-and-gates.md)。

下一步可阅读[安装 Zero](./installation.md)。
