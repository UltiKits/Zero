---
title: "Folia 与区域调度"
description: "区分全局线程、异步任务与区域所有权，并检查 Folia 插件的安全边界。"
---

Folia 将全局任务与各区域、实体拥有的工作分开。Zero 通过 `zero.executors()` 显式暴露这层区别：
`global()`、`async()`、`region(location)` 和 `entity(entity)`。**全局回调并不拥有每个玩家、背包或
区块**，entity/region executor 也只拥有对应的实体或区块。声明支持 Folia 前，请逐项检查这些操作。

## 选择发行包

Paper 和 Folia 共用 `UltiKits-Zero-Paper` 一个发行包。该发行包会在运行时检查 `io.papermc.paper.threadedregions.RegionizedServer`，并在 Folia 上选择区域化后端。两类服务器面向相同的 [Paper API 基线](./compatibility.md)。

面向 Folia 的插件需在描述文件声明 `folia-supported: true`。发行包并不会自动添加此声明，也不会检查插件的线程安全。

## 选择执行上下文

| 工作 | Zero API | Folia 上下文 |
| --- | --- | --- |
| 全局 tick、信号、重载、仓库、关闭 | `Scheduler.sync`/`runLater`/`runRepeating`、`executors().global()` | 全局区域线程 |
| 阻塞 I/O | `Scheduler.runAsync*`、`executors().async()` | 异步调度器；tick 延迟按每 tick 50 毫秒换算 |
| 位置或区块拥有的状态 | `executors().region(location)` | 拥有创建时捕获区块的 region；不跟随移动的实体 |
| 实体或玩家拥有的状态 | `executors().entity(entity)` | 拥有该实体的 region；跟随传送并在移除后 retired |
| 显式结果转交 | `execution.thenOn(...)` | 目标实体/区域上下文 |

`Executor.execute` 永远排队；`isCurrent()` 只报告所有权，不会让动作就地执行。在 Folia 上，重复任务的
初始延迟必须大于零。事件和命令回调会保留服务器调用它们时的上下文，除非显式重新调度。

## 安全转交事件工作

加入事件监听器可以记录全局活动，而不必保留实时事件或玩家对象。以下示例仅将不可变 UUID 传给已调度任务。

```java
@Component
public final class JoinAudit implements Listener {
    private final Scheduler scheduler;
    private final Logger logger;

    public JoinAudit(Scheduler scheduler, Logger logger) {
        this.scheduler = scheduler;
        this.logger = logger;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        scheduler.sync(() -> logger.info("Joined: " + id));
    }
}
```

必须在原始回调中作出是否取消事件等决定。之后再调度的操作无法更改服务器已经处理的事件。

当工作属于具体玩家时，不要绕经全局线程。以下监听器运行在玩家所属区域，并把更新排回同一个拥有上下文：

```java
@Component
public final class JoinWelcome implements Listener {
    private final ExecutionService executors;
    private final Messages messages;

    public JoinWelcome(ExecutionService executors, Messages messages) {
        this.executors = executors;
        this.messages = messages;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        executors.entity(player).execute(
                () -> messages.send(player, messages.key("shop.welcome")));
    }
}
```

`executors.entity(player)` 会跟随玩家传送；玩家在任务执行前离开时跳过动作。`PlayerHandle#execute`
是 handle 形式的等价入口，但解析 handle 需要全局线程；在区域回调里优先使用实时 `Player`。

## 部署前检查边界

- **选择 API。** 实时查询和属性访问会检查全局线程。这只确定了 Zero 的调用约定。`PlayerHandle#execute`
  会在全局线程解析后再排到实体上下文；在区域回调中持有实时 `Player` 时，请直接用
  `executors.entity(player)`。冻结后的选择仍持有实时对象。
- **UI 与玩家。** 不要假定 `executors().global()` 能让背包修改、传送或世界访问变得安全。玩家拥有的状态用
  `executors().entity(player)`，区块拥有的状态用 `executors().region(location)`。region executor 不跟随
  移动的实体；目标是实体时请切换为 entity executor。
- **跨区域工作。** 一个玩家区域上的回调不得修改另一个玩家的背包、另一个区域的方块或全局状态。为每个
  拥有者分别使用 `thenOn` 或新的 executor。
- **清理。** 玩家缓存监听器会在线程触发退出事件时清理条目。只有在上下文正确时，才能在该线程关闭要求全局
  线程的资源。否则请显式转交到 `executors().global()`。根信号会在 Zero 关闭时释放。
- **测试。** 请测试位于不同区域的玩家、跨区域移动、排队工作执行期间退出，以及仍有异步任务时禁用插件。可选的 [Folia 冒烟脚本](https://github.com/UltiKits/Zero/blob/main/scripts/folia-smoke.sh)会检查控制台成功标记。没有 `FOLIA_DOWNLOAD_URL` 的 CI 运行会跳过服务器步骤。即使控制台检查成功，也仍未覆盖玩家与区域交互。

共享的调度器契约请参阅[运行时与线程模型](../core-concepts/runtime-and-threading.md)。
