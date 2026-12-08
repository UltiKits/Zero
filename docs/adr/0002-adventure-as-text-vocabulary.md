# ADR-0002: Adventure is the portable text vocabulary in `kernel`

> English summary: Adventure value types (`Component`, `Key`, `TextColor`) may appear in `kernel`;
> runtime text machinery (`Audience`, `GlobalTranslator`, `Player`) belongs to `game` and above, and
> Adventure is always `provided` by Paper.

- 状态：accepted
- 日期：2026-12-08
- 决策者：maintainer
- 关联：`docs/ultikits-zero-design.md` §3.3、§5.6；`ARCH-Z01`、`ARCH-Z11`

## 背景

`kernel` 必须能在没有 Paper 的测试车道上运行，但文本模型不可能只由 `String` 组成：颜色、点击事件、
序列化与本地化都需要富文本值。把文本全部延后到 `game` 会让 `kernel.text` 失去意义；把 Adventure 的
全部类型放进 `kernel` 又会把 `Audience`、`GlobalTranslator` 这类运行时机制带进纯内核。

UltiTools 已经把 Adventure 视为「可移植词汇」而不是平台机制，这一判断可以沿用，但需要明确边界。

## 决策

1. `kernel` 允许使用 Adventure 的 **值类型**：`net.kyori.adventure.text.Component`、
   `net.kyori.adventure.text.format.TextColor`、`net.kyori.adventure.key.Key`。
2. `Audience`、`GlobalTranslator`、`Player`、`BossBar`、`Title` 等运行时受众或平台机制只允许出现在
   `game` 及以上的签名中。
3. `kernel` 的构建 POM 以 `provided` 声明 `adventure-api` 与 `adventure-key`；Paper 在运行时提供它们。
   发布 POM 不声明它们，shade 也不得打包它们。
4. 文本安全由 `kernel.text` 的值模型表达：`Arg.string`/`Arg.number` 默认转义 MiniMessage；
   只有显式的 `Arg.parsed`/`Text.parsed` 才解析标记。
5. 渲染与 catalog 装载属于 `TextBackend` 端口，由 `platform.paper.text` 实现；`kernel` 不持有
   MiniMessage 渲染器、不读文件、不访问服务端。

## 后果

- 正面：`kernel` 可以在纯 JUnit 下测试文本值、占位符与缺失键语义，不需要 MockBukkit。
- 正面：消费者可以直接把富文本与 Bukkit `Player` 组合，不需要转换层。
- 负面：`kernel` 的 classpath 仍需要少量 Adventure `provided` 依赖，不能用「零依赖」来简化构建。
- 负面：值类型与运行时机制的分界需要评审；把 `Audience` 带进 `kernel` 是常见错误，API 索引与
  ArchUnit 只能部分覆盖，仍需 ADR-0003 的受控类型清单。
- 负面：如果未来 Paper 更换 Adventure 版本，值类型的二进制兼容由 Paper 负责，库只能在基线内升级。

## 替代方案

- **只用 `String` 与 legacy `§` 颜色**：无法表达组件、点击事件与本地化，且与 Paper 的现代文本 API 冲突。
- **自建文本值包装**：在 1.0 前不可行；消费者仍要转换回 `Component`，并多一层依赖。
- **把 Adventure 全量放进 `kernel`**：会把 `Audience` 与平台渲染机制带进纯内核，破坏 kernel lane。

## 复核日期

2027-06-30（与 Paper/Adventure 基线升级同步）。
