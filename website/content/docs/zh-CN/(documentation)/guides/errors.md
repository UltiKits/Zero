---
title: "错误处理"
description: "按 Zero 的失败阶段阅读诊断信息，并选择安全的恢复方式。"
---

先找出失败发生在哪个阶段。激活期间，请在服务端日志中查找 `ZeroException`。命令失败时，对照发送给执行者的回执和日志。重载后检查报告以及消息目录警告。具体代码的触发条件和处理方式见[错误代码目录](../../development/error-codes.md)。

## 1. 错误来源

| 阶段 | 可能的失败 | 现象 |
| --- | --- | --- |
| 发现 | 类无法加载、声明格式错误 | `enable()` 期间抛出包含诊断项的 `ZeroException` |
| 校验 | 路由重复、bean 缺失、配置无效、`@PlayerCache` 结构错误 | `ZeroException`，可能包含多条诊断 |
| 激活 | 组件构造器或 `@PostConstruct` 抛错 | `ZeroException`，已创建对象会回滚 |
| 命令绑定 | 参数错误、发送者类型不匹配、权限拒绝 | 向执行者发送回执，不属于激活失败 |
| 命令执行 | 业务方法抛错 | 记录 `ZERO-1106`，发送 `command.error` 回执 |
| 运行时数据 | 文件损坏、写入失败、锁冲突 | 日志条目或带有 `ZERO-3xxx` 代码的异常 |
| Signals | 非主线程写入、依赖违规、effect 失败 | `ZERO-42xx` |
| 生命周期 | 非主线程关闭、关闭后继续使用 | `ZERO-5xxx` |
| 重载 | 配置校验或钩子、调度 provider、消息目录 | 模型和调度错误记入报告，消息目录警告记入日志 |

builder 参数错误和重复注册也可能在激活前抛出 `IllegalArgumentException`。插件缺少平台声明时可能抛出 `IllegalStateException`。即使外层异常没有诊断代码，也要检查它本身。

## 2. 阅读聚合异常

`ZeroPlugin` 会将启动失败传递给服务端。同一轮校验中的多个错误可能出现在同一异常中，例如：

```text
2 declaration error(s):
ZERO-2102 plugins/UltiShop/config.yml:shop.max-items: expected 1..64, got 128
ZERO-2102 plugins/UltiShop/config.yml:shop.name: must not be empty
```

可直接阅读异常消息，也可以在代码中调用 `diagnostics()` 查看条目。

把它当作待办清单处理：

1. **代码**：代码段表示所属区域，例如 `1xxx` 声明、`2xxx` 配置、`3xxx` 数据、`4xxx` 容器、`42xx` Signals、`5xxx` 生命周期。
2. **位置**：出现问题的类、方法或 `file:path`。
3. **消息**：具体违反的规则，目的是指导修复。
4. **数量**：修复列出的所有问题。重启后的后续校验还可能发现更多问题。

聚合异常的 `code()` 返回第一条诊断的代码；若聚合为空则返回 `ZERO-1100`。生命周期失败等直接创建的异常即使 `diagnostics()` 为空，也会保留自身代码。

## 3. 诊断流程

### 插件无法启用

1. 阅读异常及其 cause。聚合错误以 `N declaration error(s)` 开头。
2. 修复所有列出的位置。不了解某个代码时，请查阅[错误代码](../../development/error-codes.md)。
3. 重启。激活要么完整成功，要么全部回滚，不会留下需要手动清理的半成品实例。
4. `ZERO-5003`（不支持的服务端）目前属于规划代码，尚未发出。不支持的 Paper API 会在平台类加载时失败，请核对服务端版本和构件。
5. 单独出现 `ZERO-5004` 消息目录警告仍可激活。检查是否还有其他启动异常。

### 命令返回错误回执

1. 回执包含代码和简短消息。`ZERO-1104` 表示执行者或目标类型不匹配，`ZERO-1105` 表示权限不足，`ZERO-1103` 表示输入解析失败。
2. 这些情况不会作为方法执行失败记录。检查命令声明和执行者类型。
3. `ZERO-1106` 可能来自命令方法或 cooldown provider。原因会写入日志，执行者只收到回执。
4. 使用相同执行者类型（玩家或控制台）复现。发送者推断取决于参数类型。

### 重载失败

1. `zero.reload()` 返回 `ReloadReport`，检查 `failures()`。
2. 校验失败的模型保留旧值。`onReload` 钩子失败发生在新值安装后，因此新值仍会保留。无效 YAML 会保留旧消息目录，目录缺失则清空目录。检查日志中的 `ZERO-5004`。
3. 修复文件后再次重载，成功的文档无需重启。
4. 如果以 key 绑定的调度没有改变，可能是 provider 执行失败。报告会包含诊断，并保留旧调度。

### 启动后数据表为空

1. 查找 `ZERO-3102`。文件损坏时会被隔离为 `<table>.json.corrupt-<timestamp>`。
2. 对于 `ZERO-3103`，检查磁盘空间和文件权限。对于 `ZERO-3104`，检查写入延迟。二者都不能证明事务已经回滚。保留文件，核对受影响的数据后再重试。
3. 查找 `ZERO-3106`，确认目录未被另一个 store 占用，例如另一个插件实例或尚未退出的旧服务端进程。
4. 写入之前核对数据目录、插件名、表名和预期文件，避免把意外的空表当成正常状态。

### Signal 失败

- `ZERO-4202`：写入、computed 读取或 effect 在全局线程之外运行。使用 `scheduler.sync(...)` 切回。
- `ZERO-4204`：求值期间执行了不允许的操作，例如 computed 修改 Signal、effect 创建节点，或 `Ref` 超出本次求值生命周期。把操作移到求值之外。
- `ZERO-4201`：子 scope 依赖了兄弟或后代 scope。把依赖放在相同 scope 或祖先 scope 中。
- `ZERO-4206`：effect 彼此触发，超过 100 轮仍未稳定。打断循环；对明确不应建立依赖的读取使用 `peek()`。

## 4. 按阶段恢复

### 激活

修复全部诊断并重启。回滚会释放任务、监听器、组件、Signals、数据 store 和平台，因此无需追踪残留的半初始化状态。

### 运行时命令

执行者会收到 `command.error`（也可覆盖消息目录键），插件继续运行。如果是程序错误，就修复方法；如果属于预期的业务失败，应在方法内捕获领域异常并发送业务消息。不要吞掉异常，否则执行者看不到结果，日志也会失去上下文。

### 重载

一次重载可能成功更新一个模型，却无法更新另一个模型。记录每项诊断，并区分校验失败与钩子失败。消息目录问题需另外检查日志。

### 关闭

`Zero.close()` 在全局线程运行，会取消任务、注销监听器、关闭组件、释放 Signals、flush 数据 store 并关闭平台。该操作幂等，重复调用无效果。关闭后调度工作会以 `ZERO-5002` 失败。

## 5. 日志约定

- 使用注入的 `Logger`。它是带插件名称的插件级 logger。
- 不调用 `Bukkit.getLogger()`、`System.out` 或 `printStackTrace()`。
- 不记录密码、令牌、聊天内容、完整文件路径或 IP 地址。
- 日志行使用 `[UltiKits Zero] <CODE> <message>` 格式。框架日志已经符合此格式。自定义警告要提供足以定位对象的信息，例如玩家 UUID、表名或路由，同时避免泄露个人数据。
- 新增运行时错误时，要同时添加目录代码、触发测试和修复说明。目录检查会在生产源码中的错误代码字面量没有登记时失败。

## 6. 在业务代码中处理错误

下面假设商店服务会抛出带有 `missing()` 金额的应用异常 `InsufficientFunds`。为区分消息占位符和 `@Arg`，这里使用完整类名：

```java
@Subcommand("buy <item> [amount]")
public void buy(Player player,
                @Arg("item") Material item,
                @Arg(value = "amount", defaultValue = "1") int amount) {
    try {
        shops.buy(player, item, amount);
    } catch (InsufficientFunds failure) {
        messages.send(player, messages.key("shop.no-funds"),
                com.ultikits.zero.kernel.text.Arg.number("missing", failure.missing()));
    }
    // Let unexpected exceptions propagate: the command layer logs ZERO-1106
    // and sends command.error with the code and a short message.
}
```

- 捕获**预期的领域错误**并转换为消息目录内容。
- 让意外异常继续抛出，框架会添加上下文并发送回执。
- 不要捕获 `ZeroException` 来隐藏激活失败，否则插件会以不完整状态启动。
- 不要自动重试非幂等命令。`@UsageLimit` 只阻止并发执行。需要识别稍后到达的重复请求时，应使用持久化请求 ID。
- 回调抛出异常时事务会自动回滚。只有打算提交部分结果时，才应在回调内部捕获异常。

## 7. 测试失败路径

测试失败本身，而不只测成功路径：

- **激活**：使用故意无效的声明加载插件，断言 `ZeroException.diagnostics()` 包含预期代码和位置。
- **命令绑定**：使用错误参数调用路由，断言执行者收到 `command.error` 且方法没有运行。
- **命令执行**：让服务抛错，断言日志记录 `ZERO-1106` 并发送回执。
- **重载**：写入无效配置并调用 `reload()`，断言 `successful()` 为 false 且旧值仍生效。
- **数据**：在临时测试目录中截断 fixture，打开表并断言 `ZERO-3102`、表为空且隔离文件存在。
- **Signals**：在线程守卫返回 false 的测试中从非全局线程写入，断言 `ZERO-4202`。

自己负责的每类失败至少保留一项测试。断言应使用 `ZeroException.code()` 和 `diagnostics()`，人类可读消息不属于稳定 API。

## 8. 常见错误

| 错误 | 后果 | 修复 |
| --- | --- | --- |
| 捕获 `enable()` 的 `Exception` 后继续运行 | 插件处于半初始化状态 | 让激活失败并修复声明 |
| 捕获并忽略命令异常 | 执行者看不到结果 | 转换预期失败，其余异常继续抛出 |
| 记录后再抛出同一错误 | 重复日志 | 在边界处只记录一次 |
| 把消息文本当稳定键 | 消息可能变化 | 根据 `code()` 判断 |
| 把 `diagnostics()` 当成单条错误 | 每次只修复一项 | 遍历完整列表 |
| 从异步线程调用 `close()` | `ZERO-5001` | 在全局线程关闭 |
| 认为任何重载失败都会回滚所有模型 | 数据和逻辑不一致 | 检查 `ReloadReport.failures()` 和服务端日志 |

## 9. 相关文档

- [错误代码](../../development/error-codes.md)：完整的 `ZERO-*` 目录、分段和状态。
- [兼容性政策](../advanced/compatibility.md)：重载语义和保留键。
- [生命周期与回滚](../core-concepts/lifecycle.md)：回滚时会释放哪些资源。
- [运行时与线程](../core-concepts/runtime-and-threading.md)：调用为什么需要全局线程。
- [命令](./commands.md)：命令可能产生的回执。
- [数据](./data.md)：损坏、锁和写入失败。
