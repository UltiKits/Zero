---
title: "演示插件"
description: "构建 Zero Demo，在 Paper 上试用家园、分页菜单和物品持久化。"
---

Zero Demo 是一个独立的 Paper 插件，可用于试用默认包扫描、本地化命令、JSON 表、物品渲染、菜单和定时组件。请在隔离的测试服务器上运行。玩家无需经济或权限插件即可获得物品和传送。

## 构建本地测试 JAR

确保 `PATH` 中使用的是 JDK 25。在仓库根目录执行以下命令。[示例 POM](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/pom.xml) 以 `provided` 作用域引用 Zero，普通 Maven JAR 只包含示例类和资源，[插件描述文件](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/resources/plugin.yml) 中也没有 `libraries` 条目。

以下命令会在 `examples/zero-demo/target/` 中打出包含 Zero 类的测试插件，保留原始包名。发布时请使用 [Maven Shade](../getting-started/installation.md)。

```bash
./mvnw -B -ntp install
./mvnw -B -ntp -f examples/zero-demo/pom.xml clean package
out=examples/zero-demo/target
jar --extract --file distribution/paper/target/UltiKits-Zero-Paper-0.9.0.jar \
    --dir "$out/zero" com/ultikits/zero
jar --create --file "$out/zero-demo-local.jar" \
    -C "$out/classes" . -C "$out/zero" com/ultikits/zero -C . LICENSE
jar tf "$out/zero-demo-local.jar"
```

确认 JAR 包含 `plugin.yml`、`com/example/zerodemo/ZeroDemoPlugin.class` 和 `com/ultikits/zero/Zero.class`。停止服务器后，只把 `zero-demo-local.jar` 放入 `plugins/`。Zero 库本身无法作为服务端插件加载。

### 安装语言文件

首次启动前，将 [en.yml](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/resources/messages/en.yml) 和 [zh.yml](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/resources/messages/zh.yml) 复制到服务器的 `plugins/ZeroDemo/messages/`。示例 JAR 包含这两个文件，但不会自动解压。消息加载器会读取这个目录。将 `SERVER` 设为测试服务器根目录，然后在仓库根目录执行以下命令。

```bash
SERVER=/path/to/test-server
mkdir -p "$SERVER/plugins/ZeroDemo/messages"
cp -n examples/zero-demo/src/main/resources/messages/*.yml "$SERVER/plugins/ZeroDemo/messages/"
```

启动后检查 `config.yml` 和激活摘要。出现 `ZERO-5004` 时检查消息文件并重启。

## 验证命令

在控制台执行 `zero-smoke`，空服务器应输出 **ZERO-SMOKE OK selection=0**。[测试命令](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/java/com/example/zerodemo/SmokeCommand.java) 会写入并读回一条记录、渲染一块石头并统计在线玩家人数。要验证持久化，请先保存家园，然后正常停止并重启服务器，再列出家园。

| 游戏内命令 | 验证内容 |
| --- | --- |
| `/spawn` 或 `/hub` | 传送到世界出生点并查看问候语。三秒内再次执行，检查冷却时间。 |
| `/home set base`、`/home list`、`/home tp base` | 保存位置，按名称列出玩家家园，在 `tp` 后试用 Tab 补全。 |
| `/home menu`、`/home delete base` | 在菜单中选择前七个家园中的一个查看名称，再用命令删除位置。 |
| `/shop` 或 `/items` | 翻页并选择一种物品领取一个。图标使用 Paper 原生稀有度组件。 |
| `/kit save`、`/kit give` | 保存手持物品并恢复副本。领取成功后会显示本地化标题。 |

## 了解实现

- [ZeroDemoPlugin](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/java/com/example/zerodemo/ZeroDemoPlugin.java) 注册家园名称补全，并从 [DemoConfig](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/java/com/example/zerodemo/DemoConfig.java) 读取心跳周期和延迟。修改 `demo.heartbeat-ticks` 或 `demo.heartbeat-delay` 后重启。测试命令不会调用 `zero.reload()`。
- [JoinListener](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/java/com/example/zerodemo/JoinListener.java) 从配置读取欢迎延迟，从 `demo.welcome` 消息键读取问候语。
- [MarketStock](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/java/com/example/zerodemo/MarketStock.java) 演示信号和定时更新。[商店命令](https://github.com/UltiKits/Zero/blob/main/examples/zero-demo/src/main/java/com/example/zerodemo/ShopCommand.java) 可以独立发放物品。

[Paper](https://github.com/UltiKits/Zero/blob/main/scripts/paper-smoke.sh) 和 [Folia](https://github.com/UltiKits/Zero/blob/main/scripts/folia-smoke.sh) 测试脚本会查找 `ZERO-SMOKE OK`。脚本目前分别复制精简的示例 JAR 和库文件。CI 跳过测试或只通过编译时，无法据此判断插件是否成功加载。Zero 在 Folia 上会自动选择区域化后端，但插件仍需自行声明支持 Folia 并保证世界访问符合区域线程规则。以上操作以 Paper 为目标。
