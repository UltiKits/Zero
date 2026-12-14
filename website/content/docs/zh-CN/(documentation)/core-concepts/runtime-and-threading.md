---
title: "运行时与线程模型"
description: "为每项操作选择正确线程，并了解调度器、服务初始化、Folia 所有权与关闭行为。"
---

请为每项操作选择执行上下文。能够在工作线程上取得一个服务，并不表示可以在该服务上调用任意方法。

| 线程约定 | 含义 | 示例 |
| --- | --- | --- |
| `GLOBAL` | Paper 主线程，或 Folia 全局 tick 线程 | 绑定模型、查询仓库、求值实时选择、写入信号、关闭 Zero |
| `ASYNC` | 工作线程 | `@Async` 命令主体、信号加载器、JSON 写入器 |
| `CALLER` | 可在调用线程安全执行 | 创建 `Ticks`、`Text` 或 `Query`，向调度器提交工作 |

只有特定操作会进行线程检查。在线程错误地执行重载或关闭时会得到 `ZERO-5001`，操作实时选择时会得到 `ZERO-5005`，修改信号时会得到 `ZERO-4202`。另一些操作完全依赖调用方遵守约定。

## 在线程之间传递值

在 Paper 上，请先在主线程取得所需数据，再将不可变值传给工作线程，并把服务器更新安排回主线程。以下方法使用可写目录中的文件路径，以及插件拥有的日志记录器。

```java
void exportOnline(Zero zero, Path file, Logger logger) {
    Scheduler scheduler = zero.scheduler();
    List<String> names = zero.selection().onlinePlayers().toList().stream()
            .map(Player::getName)
            .toList();
    scheduler.runAsync(() -> {
        try {
            Files.write(file, names);
            scheduler.sync(() -> logger.info("Exported " + names.size() + " names"));
        } catch (IOException failure) {
            logger.log(Level.WARNING, "Could not write " + file, failure);
        }
    });
}
```

选择对象的 `snapshot()` 只会固定成员关系，仍然持有实时玩家、实体或区块。在线程池中使用前，请先复制名称、UUID 或其他不可变值。仓库 `findAll()` 也会在不可变列表中返回实时实体。所有仓库访问，包括读取和事务，都应在全局线程执行。

## 调度

| 方法 | 执行位置 | 是否重复 |
| --- | --- | --- |
| `sync(action)` | 调度器可执行时尽快在全局线程执行 | 否 |
| `runLater(delay, action)` | 全局线程 | 否 |
| `runRepeating(delay, period, action)` | 全局线程 | 是 |
| `runAsync(action)` | 工作线程 | 否 |
| `runAsyncRepeating(delay, period, action)` | 工作线程 | 是 |

每次调用都会返回一个 `TaskHandle`。调度器会将 `sync` 排入队列并立即返回。重复任务会收到自己的句柄，可以自行取消。可使用 `Ticks.of(20)`、`Ticks.ofSeconds(1)` 或 `Ticks.of(Duration.ofSeconds(1))` 表示名义上的一秒。周期必须大于零。服务器卡顿可能延长实际经过的时间。

```java
scheduler.runRepeating(Ticks.of(20), Ticks.of(20), task -> {
    if (queue.isEmpty()) {
        task.cancel();
        return;
    }
    queue.remove().run();
});
```

示例中的 `queue` 是只能在全局线程访问的 `Queue<Runnable>`。组件方法上的 `@Scheduled` 默认在全局线程运行，设置 `async = true` 后改为工作线程。`periodKey` 和 `delayKey` 引用通过 `ZeroBuilder.scheduleTicks` 注册的 tick 提供器。重载时会重启使用这些键的任务。有关详细信息，请参阅[调度指南](../guides/scheduling.md)。

## 执行上下文

`zero.executors()` 把执行上下文显式表达出来，而不是让所有操作看起来都运行在同一个线程上。同一套代码
在 Paper 与 Folia 上都可用。

| 意图 | Executor | Paper | Folia |
| --- | --- | --- | --- |
| global 状态或全局 tick | `global()` | 主线程 | global region 线程 |
| 阻塞 I/O | `async()` | 异步池 | 异步池 |
| 区块或位置所属状态 | `region(location)` | 主线程 | 拥有创建时捕获区块的 region |
| 实体或玩家所属状态 | `entity(entity)` | 主线程 | 拥有该实体的 region，跟随传送 |

`Executor.execute` 永远排队，即使 `isCurrent()` 为 true 也不会就地执行。`isCurrent()` 只是所有权
查询，不是跳过队列的许可。这里故意没有 `main()`，也没有阻塞的 `join()`：Folia 没有单一主线程，阻塞
global 线程可能死锁。

```java
zero.executors().async(() -> database.loadPlayer(playerId))
        .thenOn(player, data -> player.sendMessage("已加载 " + data.name()))
        .onError(failure -> zero.logger().log(Level.WARNING, "加载失败", failure));
```

供应商在工作线程运行，不得触碰实时服务器状态；`thenOn(player, ...)` 在玩家所属上下文交付。实体已被
移除或 handle 不存在时回调被跳过。entity/region executor 只授予该实体或区块的拥有权；其他 region、
全局配置、仓库、信号和跨实体状态仍各自遵守线程契约。完整约定见[执行上下文](../../api-reference/execution.mdx)。

## 会初始化服务的调用

- 首次打开 UI、数据存储或未声明配置的调用必须在 `GLOBAL` 执行。绑定配置和首次读取数据表可能涉及文件 I/O。
- `messages()`、`items()`、`selection()`、`signals()` 和 `executors()` 可以在调用线程初始化。面向实时受众渲染内容或修改状态仍可能需要服务器线程。
- 状态信号或 `AsyncSignal` 允许工作线程读取快照。计算信号读取、写入、效果、刷新和作用域释放则在全局线程运行。请传递不可变值。
- `@Async` 会在参数绑定完成后将命令主体移到后台。类型为 `Player` 的参数仍表示实时状态。请在分派前复制所需值，或在合适的服务器线程执行操作。

## Folia 与关闭

在 Folia 上，全局线程本身并不能取得玩家背包或区域拥有的区块的访问权。请使用
`executors().entity(player)` 或 `executors().region(location)` 表达该拥有权；将 Paper 回调改为异步前，
请查看[Folia 与区域调度](../advanced/folia-and-regions.md)。

关闭 `Zero` 实例会取消它的定时任务和执行上下文任务，并通过 `ZERO-5002` 拒绝新提交。取消时已经运行的
工作线程仍可能继续执行。请让长任务可以应对关闭，并避免在阻塞全局线程的代码中等待全局线程完成工作。
