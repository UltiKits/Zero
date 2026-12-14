# UltiKits Zero

[![CI](https://github.com/UltiKits/Zero/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/UltiKits/Zero/actions/workflows/ci.yml)
[![Java 25](https://img.shields.io/badge/Java-25-orange)](COMPATIBILITY.md)
[![Paper 26.3](https://img.shields.io/badge/Paper-26.3-blue)](COMPATIBILITY.md)
[![Folia](https://img.shields.io/badge/Folia-supported-blueviolet)](COMPATIBILITY.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

[English](README.md) · [中文导读](website/content/docs/zh-CN/%28documentation%29/getting-started/index.mdx) · [文档站](https://ultikits.github.io/Zero/zh-CN/) · [快速开始](docs/quickstart.zh-CN.md) · [API 参考](website/content/docs/zh-CN/api-reference/index.mdx) · [更新日志](CHANGELOG.md)

UltiKits Zero 是供 **Paper 和 Folia 插件开发者**使用的 Java 库。可以先在现有 `JavaPlugin` 中
注册一条带类型检查的命令，再按需加入配置、国际化消息、菜单和数据存储。每个插件独立管理自己的实例，
无需安装前置插件、使用全局注册表或额外引入服务器之外的第三方运行时库。

Paper 与 Folia 的差异保持显式：`zero.executors()` 提供 global、async、region 和 entity 四种执行
上下文，`Execution` 链把异步结果送回玩家或实体所属的上下文，但不会假装所有 region 共享同一个线程。

当前源码版本为 **0.9.0**，使用 **JDK 25**。1.0 前的 API 仍处于实验阶段。请先核对
[支持的 Paper 版本](COMPATIBILITY.md) 和 [Folia 线程限制](website/content/docs/zh-CN/%28documentation%29/advanced/folia-and-regions.md)。
本页与当前英文版同步，详细指南以英文为准。

## 在 Paper 上运行第一条命令

[快速开始](docs/quickstart.md) 带你实现 `/hello Alex`，执行后会收到 **Hello, Alex!**。
教程包含 Maven 项目、两个 Java 类、消息文件和声明了 `api-version: '1.21'` 的 `plugin.yml`。
Maven Shade 将 Zero 一起打进插件。

也可以直接从教程生成工程。准备好 JDK 25、Python 3 和 unzip，在刚检出的仓库根目录执行以下命令。
仓库自带 Maven Wrapper。

```bash
./mvnw -B -ntp install
python3 scripts/quickstart.py
unzip target/hello-zero.zip -d target
./mvnw -B -ntp -f target/hello-zero/pom.xml package
```

测试服停服后，只把 `target/hello-zero/target/hello-zero-1.0.0.jar` 放进 `plugins/`。
启动 Paper，在控制台输入 `hello Alex`。修改 `plugins/HelloZero/messages/en.yml` 后重启，
就能看到新的问候语。要继续开发，请先把 ZIP 解压到仓库之外，避免根目录的 `clean` 清除 `target/` 下的改动。

## 接入已有插件

在 Maven 组 `com.ultikits` 下选一个发行包，再选一种加载方式。

| 目标服务器 | Maven 构件 | 主类 |
| --- | --- | --- |
| Paper 和 Folia，启动时自动选择后端 | `UltiKits-Zero-Paper` | `extends ZeroPlugin` |

- 选用 [Shade 与包重定位](docs/quickstart.md#package-zero-with-maven-shade) 可以分发单个插件 JAR。
  在本仓库执行 `./mvnw install` 后，插件构建就可以使用本地版本。
- 选用 [Paper libraries](docs/quickstart.md#paper-libraries) 或
  [Paper 插件加载器](docs/quickstart.md#paper-plugin-loader) 时，将 Zero 的依赖范围设为
  `provided`。部署前确认服务器的 Maven 镜像能解析指定版本。Zero 本身不会下载依赖。

教程使用 `ZeroPlugin` 管理启停和主类包扫描。若已有插件继承了 `JavaPlugin`，可以只替换教程的主类，
保留 [HelloCommand 和资源文件](docs/quickstart.md#2-create-the-plugin)。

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
        if (!new File(getDataFolder(), "messages/en.yml").exists()) {
            saveResource("messages/en.yml", false);
        }
        zero = Zero.builder(this, PaperPlatform.create(this))
                .command(HelloCommand.class)
                .enable();
    }

    @Override
    public void onDisable() {
        if (zero != null) {
            zero.close();
            zero = null;
        }
    }
}
```

手动构建时只在调用 `scan(...)` 后扫描包。也可以直接用 `command`、`component` 和 `config`
逐个声明类。显式声明与扫描可以并用，同一个类只会安装一次。
[渐进式接入](website/content/docs/zh-CN/%28documentation%29/getting-started/progressive-adoption.md) 介绍服务首次使用的线程要求和自定义平台的双参数入口。

## 按任务查找示例

| 任务 | 使用指南 | 代码或参考 |
| --- | --- | --- |
| 解析命令并注入 YAML 配置 | [命令](website/content/docs/zh-CN/%28documentation%29/guides/commands.md) · [配置](website/content/docs/zh-CN/%28documentation%29/guides/configuration.md) | [普通 JavaPlugin](examples/zero-plain/README.md) |
| 多语言消息和物品展示 | [消息](website/content/docs/zh-CN/%28documentation%29/guides/messages.md) · [物品](website/content/docs/zh-CN/%28documentation%29/guides/items.md) | [综合示例](examples/zero-demo/README.md) |
| 保存和查询 JSON 数据 | [数据存储](website/content/docs/zh-CN/%28documentation%29/guides/data.md) | [仓储与事务](website/content/docs/zh-CN/api-reference/data.mdx) |
| 库存变动时刷新菜单 | [菜单与对话框](website/content/docs/zh-CN/%28documentation%29/guides/menus-and-dialogs.md) · [响应式状态](website/content/docs/zh-CN/%28documentation%29/guides/signals.md) | [实用配方](docs/cookbook.md) |
| 调度任务或筛选在线玩家 | [调度](website/content/docs/zh-CN/%28documentation%29/guides/scheduling.md) · [选择器](website/content/docs/zh-CN/%28documentation%29/guides/selection.md) | [线程模型](website/content/docs/zh-CN/%28documentation%29/core-concepts/runtime-and-threading.md) |
| 等待玩家下一次点击或选取方块 | [调度与监听器](website/content/docs/zh-CN/%28documentation%29/guides/scheduling.md) | [实用配方](docs/cookbook.md) |
| 排查故障 | [首次启动检查](website/content/docs/zh-CN/%28documentation%29/getting-started/troubleshooting.md) · [错误处理](website/content/docs/zh-CN/%28documentation%29/guides/errors.md) | [错误码表](docs/error-codes/README.md) |
| 迁移或升级插件 | [从 UltiTools 迁移](docs/migration/ultitools.md) · [Zero 版本升级](docs/deprecation.md) | [0.9.0 说明](docs/releases/0.9.0.md) |

## 参与开发

使用 JDK 25 执行 `./mvnw -B -ntp clean verify`。发行包位于
`distribution/paper/target/`。`qa` 模块还会生成 `structure-report.md`。
[仓库结构](docs/architecture/current-tree.md) 说明了各模块的边界和它们与公共 API 的关系。

[文档地图](docs/README.md) · [构建与检查](PROJECT.md) · [贡献指南](CONTRIBUTING.md) · [文档站开发](website/README.md) · [MIT 许可证](LICENSE)
