---
title: "分层与功能切片"
description: "了解 Zero 的模块依赖方向、八个功能切片、发布产物与平台类型约束。"
---

**分层**约束依赖方向。**功能切片**按用途组织代码，例如文本和配置。`Messages` 是文本切片的 API 门面，`AdventureTextBackend` 是对应的平台适配器。门面依赖 kernel 端口，因此可替换适配器而无需导入其实现。

## 四个层次，一个依赖方向

```text
bootstrap ──┬──▶ api ──▶ kernel
            └──────────▶ kernel
platform  ──┬──▶ api
            └──────────▶ kernel
```

箭头表示编译期依赖。运行时，插件通过 API 提供 `Platform`，使 bootstrap 无需编译期依赖适配器实现也能完成组装。

| 层 | 内容 | 可以导入 | 禁止导入 |
| --- | --- | --- | --- |
| `kernel` | 纯契约和机制 | Java 与 Adventure 值类型 | `org.bukkit`、`io.papermc`、`com.mojang`、`net.minecraft` |
| `api` | 面向插件作者的契约、端口、`Platform` | `kernel` | 任何实现模块 |
| `platform` | `data`、`bukkit`、`paper` 适配器，包括 Paper 与 Folia 运行时后端 | `api`、`kernel` 及更底层的平台模块 | `bootstrap` |
| `bootstrap` | `Zero`、`ZeroBuilder` 和组合逻辑 | `api` 与 `kernel` | 编译类路径中的实现模块，测试范围可使用这些模块 |

Bootstrap 是组合根。它依据 ADR-0006 的例外规则连接底层实现。平台入口包也可依据 ADR-0014 组装底层实现。普通代码通过契约跨越切片边界。

`distribution/paper` 模块会将相关模块打包为一个自包含 JAR。`ZeroPlugin` 基类和 `PaperPlatform` 工厂位于 `paper` 平台模块，`FoliaPlatform` 位于 `platform.folia`。不参与发布的 `qa` 模块承载仓库门禁。

## 八个功能切片

| 切片 | 契约包 | 负责内容 |
| --- | --- | --- |
| `runtime` | `kernel.runtime`、`api.runtime` | 容器、生命周期、调度、诊断、选择、信号和错误 |
| `command` | `kernel.command`、`api.command` | 声明、路由编译、参数类型和建议 |
| `config` | `kernel.config`、`api.config.spi` | 类型化 YAML 模型、约束和转换器 |
| `text` | `kernel.text`、`api.text` | `Text`、消息目录和语言解析 |
| `item` | `api.item` | 不可变物品规格、标记和编码 |
| `data` | `kernel.data` | 实体、仓库、查询、分页和事务 |
| `ui` | `api.ui` | 菜单、分页、对话框和表单 |
| `entry` | `api.entry`、根包 | `Zero`、`ZeroBuilder`、`PlatformFactory` 和平台工厂 |

切片可以导入其他切片的根包、`.spi` 包，以及 `.annotation` 等声明过的子包。选择和信号 API 均属于 `runtime`（ADR-0017、ADR-0018）。

## 八个模块，一个产物

| 目录 | 层 | 是否独立发布 |
| --- | --- | --- |
| `kernel` | kernel | 否 |
| `api` | api | 否 |
| `data` | platform | 否 |
| `bukkit` | platform | 否 |
| `paper` | platform | 否 |
| `bootstrap` | bootstrap | 否 |
| `qa` | gate | 否 |
| `distribution/paper` | distribution | **是**，`UltiKits-Zero-Paper` |

Maven 会将实现依赖排除在契约模块之外。`kernel` 的类路径不包含 `paper-api`，`api` 不依赖实现模块，`bootstrap` 的编译类路径也不包含实现模块（`ARCH-Z22`）。发布的 POM 不声明第三方运行时依赖。

## 受约束的平台类型

`api` 和 `kernel` 中公共方法及构造器签名的类型白名单包括 `Player`、`CommandSender`、`ItemStack`、`Location`、`World`、`Entity`、`Material`、`NamespacedKey`、`Plugin`、`DataComponentType`、`Component`、`Audience`、`EntityType` 和 `Chunk`。`PlatformTypeAllowlistTest` 会执行此约束。新增类型需要通过 ADR 讨论（ADR-0003，由 ADR-0017 扩展）。

该测试会检查原始参数及返回类型，包括通过外层类识别的嵌套类型，但不会检查所有泛型参数。插件代码仍可直接使用 Bukkit 类型。

## 约束的检查位置

- [架构规则](../../development/architecture-rules.md)，包含检查器清单及状态。
- [仓库结构](../../development/repository-tree.md)，说明已发布的包结构和端口。
- [ADR-0001](../../development/adrs/0001-four-layers-and-eight-slices.md) 与 [ADR-0013](../../development/adrs/0013-ten-modules-three-artifacts.md)，记录拓扑设计决策。
- [构建与质量门禁](../../development/build-and-gates.md)，列出每项更改都必须满足的不变量。
