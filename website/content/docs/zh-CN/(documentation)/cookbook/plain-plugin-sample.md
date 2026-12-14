---
title: "普通 JavaPlugin 示例"
description: "保留自己的 JavaPlugin 生命周期，同时让 Zero 托管一条命令和一个配置模型。"
---

Zero Plain 保留原有的 `JavaPlugin` 生命周期，同时让 Zero 创建一条命令并绑定一个配置模型。它使用显式声明，不执行包扫描。

## 在 Paper 测试服务器运行

在仓库根目录使用 JDK 25 自带的 `jar`，Maven 也使用该 JDK。[示例 POM](https://github.com/UltiKits/Zero/blob/main/examples/zero-plain/pom.xml) 使用 `provided` 作用域，[plugin.yml](https://github.com/UltiKits/Zero/blob/main/examples/zero-plain/src/main/resources/plugin.yml) 未声明 `libraries`。下面的命令会把示例和 Zero 类打进一个本地测试 JAR。

```bash
./mvnw -B -ntp install
./mvnw -B -ntp -f examples/zero-plain/pom.xml clean package
out=examples/zero-plain/target
jar --extract --file distribution/paper/target/UltiKits-Zero-Paper-0.9.0.jar \
    --dir "$out/zero" com/ultikits/zero
jar --create --file "$out/zero-plain-local.jar" \
    -C "$out/classes" . -C "$out/zero" com/ultikits/zero -C . LICENSE
jar tf "$out/zero-plain-local.jar"
```

确认 JAR 包含 `plugin.yml`、`messages/en.yml`、`com/example/zeroplain/PlainPlugin.class` 和 `com/ultikits/zero/Zero.class`。此测试包保留 Zero 的原始包名。分发插件时，请使用 [Maven Shade 重定位包名](../getting-started/installation.md)。停止服务器后只把 `examples/zero-plain/target/zero-plain-local.jar` 放到 `plugins/`。

1. 启动 Paper，日志应显示零个扫描类、一个配置和一个命令。检查 `plugins/ZeroPlain/plain.yml` 和 `plugins/ZeroPlain/messages/en.yml`。
2. 执行 `greet Alex` 或 `/greet Alex`，应先显示 **Hello Alex.**，再显示生命周期说明。
3. 将 `plain.yml` 中的 `greet.announce` 改为 `false` 并重启，确认只显示问候语。

## 查看代码

[PlainPlugin](https://github.com/UltiKits/Zero/blob/main/examples/zero-plain/src/main/java/com/example/zeroplain/PlainPlugin.java) 在启用 Zero 前复制[英文消息文件](https://github.com/UltiKits/Zero/blob/main/examples/zero-plain/src/main/resources/messages/en.yml)。配置在激活时绑定，因此 [GreetCommand](https://github.com/UltiKits/Zero/blob/main/examples/zero-plain/src/main/java/com/example/zeroplain/GreetCommand.java) 构造器可以请求 `Messages` 和 [PlainConfig](https://github.com/UltiKits/Zero/blob/main/examples/zero-plain/src/main/java/com/example/zeroplain/PlainConfig.java)。

```java
zero = Zero.builder(this, PaperPlatform.create(this))
        .command(GreetCommand.class)
        .config(PlainConfig.class)
        .enable();
```

插件在 `onDisable()` 关闭实例。要尝试发现机制，可将两个声明替换为 `.scan("com.example.zeroplain")`，然后重复上述检查。如果改用 `ZeroPlugin`，请把消息文件的解压步骤移到 `configure(ZeroBuilder)` 并移除手动生命周期方法。更多取舍见[渐进式接入](../getting-started/progressive-adoption.md)。
