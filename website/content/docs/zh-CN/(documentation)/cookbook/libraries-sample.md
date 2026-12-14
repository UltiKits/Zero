---
title: "Paper libraries 示例"
description: "验证 Paper 能在插件加载前解析 Zero。"
---

此示例验证 Paper 能在加载 [LibrariesDemoPlugin](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo-libraries/src/main/java/com/example/zerolibraries/LibrariesDemoPlugin.java) 前解析 Zero。它没有命令、监听器或配置。想看交互式示例，请查看[普通 JavaPlugin 示例](./plain-plugin-sample.md)。

## 检查两个依赖声明

- [pom.xml](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo-libraries/pom.xml) 以 `provided` 声明 `com.ultikits:UltiKits-Zero-Paper:0.9.0`，Maven 在编译时使用它，打包时不包含这些类。
- [plugin.yml](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo-libraries/src/main/resources/plugin.yml) 在 `libraries` 中声明相同坐标，Paper 在启动时通过服务器配置的 Maven 镜像和本地缓存提供这些类。

本地 Maven 安装只满足编译，Paper 的依赖解析器 也必须能获取相同版本。离线或未发布时请使用 [Shade 方式](../getting-started/installation.md)。

## 构建和验证

使用 JDK 25 在仓库根目录运行以下命令。第一行将当前检出的版本安装到本地仓库，若 Maven 已能获取测试版本，可跳过这一步。

```bash
./mvnw -B -ntp install
./mvnw -B -ntp -f examples/zero-demo-libraries/pom.xml clean package
jar tf examples/zero-demo-libraries/target/zero-demo-libraries-0.9.0.jar
```

1. 确认 JAR 包含 `plugin.yml` 和 `LibrariesDemoPlugin.class`，且不含 `com/ultikits/zero/`。
2. 停止 Paper 测试服务器后，只把 `zero-demo-libraries-0.9.0.jar` 复制到 `plugins/`。启动服务器，确保其能访问所配置的仓库。
3. 日志应显示 `ZeroDemoLibraries` 启用，且 `[UltiKits Zero] Scanned` 摘要中有零条命令。若服务器的 `libraries/` 已有缓存，可能不会重新下载。

若服务器在打印摘要前启动失败，请比对两处版本号、检查服务器的依赖解析日志，并确认镜像上同时存在 POM 和 JAR。请将此模式与 Shade 和[自定义 Paper 插件加载器](../getting-started/installation.md) 分开使用。
