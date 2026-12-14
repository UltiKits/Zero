---
title: "错误与 API 稳定性"
description: "按错误码定位启动、重载、命令与线程问题，并了解实验性 API 的升级约定。"
---

启动失败时，请从第一个错误码、发生位置和底层异常开始排查。[错误目录](../../development/error-codes.md)列出了每个错误的触发条件、恢复步骤和测试，并注明错误码是当前启用还是预留状态。

## 阅读错误信息

`ZeroException` 携带一个 `ErrorCode`。声明失败也可能携带多个 `Diagnostic` 条目。若列表非空，其首条诊断决定异常代码。`ZERO-1100` 是通用声明失败代码。下面是两个字段无效时的报告示例。

```text
2 declaration error(s):
ZERO-2102 plugins/Shop/config.yml:shop.stock: expected 1..99, got 0
ZERO-2102 plugins/Shop/config.yml:shop.title: must not be empty
```

普通插件可以添加上下文，同时保留启动异常并交还给服务器。

```java
try {
    zero = builder.enable();
} catch (ZeroException failure) {
    getLogger().severe("Shop startup failed with " + failure.code().code());
    failure.diagnostics().forEach(d -> getLogger().severe(d.format()));
    throw failure;
}
```

错误使用构建器也可能抛出标准 Java 异常。例如，重复的参数解析器会抛出 `IllegalArgumentException`，在激活前调用 `zero()` 则会抛出 `IllegalStateException`。报告问题时请保留原始异常原因。

## 从哪里开始排查

| 错误码范围 | 优先检查 |
| --- | --- |
| `ZERO-1xxx` | 路由结构、参数类型、发送者和权限 |
| `ZERO-2xxx` | YAML 路径、转换、约束和文件权限 |
| `ZERO-3xxx` | 实体结构、目录锁、隔离的数据表和磁盘状态 |
| `ZERO-41xx` | 构造器依赖图、重复名称、玩家缓存字段或调度提供器 |
| `ZERO-42xx` | 信号所有权、线程、求值和释放 |
| `ZERO-5xxx` | 生命周期状态、全局线程、语言目录和服务器环境 |

## 根据操作选择恢复方式

- **启动。** 修复失败步骤报告的所有诊断，然后重新启动。[回滚流程](./lifecycle.md)会释放此前注册的资源。
- **重载。** 检查 `ReloadReport.failures()` 和语言目录警告。未通过验证的模型会保留原值；`onReload()` 钩子失败时，新值已经安装。
- **命令。** 处理器异常会记录 `ZERO-1106` 并发送错误回执。参数绑定、权限和发送者检查失败可能只生成回执，不会记录执行错误。
- **线程。** 将受影响的操作移到[所需线程](./runtime-and-threading.md)。关闭后请丢弃过期服务引用，并让下一次激活创建新实例。

## 升级实验性 API

[API 索引](https://github.com/UltiKits/Zero/blob/main/compatibility/api-index.json)记录每个公共类型的状态。[API 参考](../../api-reference/index.mdx)按用途分组，并链接到类型源码。当前 0.x API 仍属实验性，次版本可能调整签名。移除公共类型前必须登记弃用信息并更新变更日志。

升级依赖前，请阅读[变更日志](../../development/changelog.md)和[弃用记录](../../development/deprecation.md)，重新构建插件，并检查打包后的 JAR 和支持的服务器版本。特别留意 `ZeroPlugin` 基类、平台工厂以及自定义平台端口的实现。
