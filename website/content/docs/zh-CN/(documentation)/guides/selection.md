---
title: "Selection 查询"
description: "延迟查询在线玩家、已加载实体与区块，并理解快照、句柄和线程约束。"
---

`zero.selection()` 是一套针对服务端的轻量查询 API，可查询在线玩家、已加载实体和已加载区块。Selection 是惰性的，先描述筛选和数量限制，再调用终端操作执行查询。API 还提供基于 UUID 的玩家或实体**句柄**，让保存的引用在重新连接后仍然有效。

本指南从附近广播开始，介绍实时与快照结果、排序、句柄、线程以及性能注意事项。假设你已使用过 `for (Player p : Bukkit.getOnlinePlayers())` 并手动检查 `distanceSquared`。

## 1. 查询如何执行

Selection 描述了从选择到执行的一系列步骤。

```text
工厂查询 → 筛选 → 限制数量 → 终端操作
```

- `playersNear(...)` 返回**实时** Selection，即延迟执行的查询。
- `filter(...)` 和 `limit(...)` 添加处理阶段，但不会立刻执行。
- `forEach`、`toList`、`count` 和 `exists` 会执行整条流水线。
- `snapshot()` 冻结成员；`first()` 冻结零个或一个元素。

因为查询延迟到调用终端操作时才执行，实时 Selection 看到的是**执行时**的服务端状态，而不是创建时的状态。这适用于“现在竞技场附近的所有人”，但不适用于把结果交给其他线程或在玩家移动后继续使用。

## 2. 广播给附近玩家

```java
SelectionService selection = zero.selection();

selection.playersNear(spawn, 10)
        .filter(player -> !player.equals(sender))
        .filter(player -> player.hasPermission("ultishop.notify"))
        .forEach(player -> player.sendMessage("Shop restocked!"));
```

`playersNear` 按距离排序；距离相同时按 UUID 排序，因此顺序稳定。两个筛选器按照调用顺序应用于实时结果。

## 3. 工厂和排序

| 工厂 | 返回值 | 结果顺序 | 说明 |
| --- | --- | --- | --- |
| `onlinePlayers()` | `LiveSelection<Player>` | 名称（忽略大小写），然后 UUID | 包含所有在线玩家 |
| `playersNear(location, radius)` | `LiveSelection<Player>` | 最近优先，距离相同时按 UUID | 半径单位为方块，`0` 表示锚点本身 |
| `playersWithPermission(node)` | `LiveSelection<Player>` | 名称，然后 UUID | 每次执行查询时检查权限 |
| `entitiesNear(location, radius)` | `LiveSelection<Entity>` | 最近优先，距离相同时按 UUID | 包含玩家 |
| `entitiesOfType(type)` | `LiveSelection<Entity>` | UUID | 查询所有世界 |
| `entitiesInWorld(world)` | `LiveSelection<Entity>` | UUID | 仅包含已加载实体 |
| `loadedChunksNear(location, radius)` | `LiveSelection<Chunk>` | 距离平方，然后 X 和 Z | 不会加载区块 |
| `player(uuid)` | `PlayerHandle` | — | 实时句柄 |
| `entity(uuid)` | `EntityHandle` | — | 实时句柄 |

工厂可以在任意线程调用，但实时 Selection 的终端操作必须在全局线程执行。

参数限制如下：location、world、permission、type 或 UUID 为 null 时抛出 `NullPointerException`；负数或非有限半径抛出 `IllegalArgumentException`。创建查询时会捕获世界引用和坐标，之后修改 `Location` 不会移动锚点。玩家和实体查询使用方块为单位的球体范围。区块半径按各轴的区块数量计算，所以 `loadedChunksNear(anchor, 1)` 可能包含完整的 3 × 3 方格。

## 4. 阶段按调用顺序执行

`filter` 和 `limit` 不能随意调换顺序：

```java
// First five online players, then the VIPs among them.
selection.onlinePlayers().limit(5).filter(this::isVip).toList();

// All VIPs, then the first five.
selection.onlinePlayers().filter(this::isVip).limit(5).toList();
```

`limit(0)` 合法，结果为空。负数限制会抛出 `IllegalArgumentException`。筛选谓词抛出的异常会继续传播，已经发生的副作用不会回滚。请保持谓词无副作用。

## 5. 实时结果和快照

```java
LiveSelection<Player> nearby = selection.playersNear(arena, 20);

SnapshotSelection<Player> participants = nearby.snapshot();  // frozen membership
List<UUID> ids = participants.toList().stream().map(Player::getUniqueId).toList();

liveCheck(nearby);   // may see a different set
```

- `snapshot()` 捕获当前成员，之后的加入、离开、移动和世界切换不会改变成员集合。
- `first()` 捕获零个或一个元素，并返回 `SingleSelection`。
- 元素引用并非副本。捕获的 `Player` 仍是实时对象，冻结的是成员关系和引用，不是玩家状态。
- 对实时 Selection 调用 `snapshot()` 或 `first()` 会立即执行查询，因此需要全局线程。
- 快照成员关系可在任意线程读取，但访问其中捕获的对象仍须遵守服务端线程规则。

需要跨线程传递、遍历并修改世界，或为分页获取稳定数量时使用快照。操作目标应是“当前在此处的人”时使用实时 Selection。

## 6. 句柄：跨时间访问同一对象

句柄根据标识符解析实时对象：

```java
PlayerHandle handle = selection.player(uuid);

if (handle.isPresent()) {
    String name = handle.name().get();
    double health = handle.health().get();
    zero.logger().info(name + " has " + health + " health.");
}
```

与 `Player` 引用不同，句柄每次调用时都会重新解析玩家。同一玩家断开后重新连接仍可通过句柄访问；离线期间句柄为**不存在**状态。

| 成员 | 含义 |
| --- | --- |
| `isPresent()` | 对象当前是否存在 |
| `toOptional()` | 当前对象，或空值 |
| `ifPresent(action)` | 对象存在时调用操作 |
| `uuid()` | 稳定标识符，可在任意线程获取 |
| `name()`、`health()`、`location()` | 实时属性视图 |
| `teleport(destination)` | 对当前玩家执行操作 |
| `execute(action)` | 在全局线程解析目标，再排队到实体所属上下文 |
| `EntityHandle.isValid()`、`remove()`、`type()` | 实体专属操作 |

不存在时的行为：

- `isPresent()`、`toOptional()` 和 `ifPresent(...)` 不会因对象缺失而抛错。
- 对不存在的目标调用 `get()`、`set` 或执行操作会抛出 `NoSuchElementException`。
- 获取访问器 不会解析目标，也不会抛错。
- `PlayerHandle.health().set(NaN)` 会在访问 Bukkit 前拒绝；其他范围校验交由 `Player#setHealth` 执行。

竞技场成员、邮件收件人或商店所有者等之后才会访问的目标适合使用句柄。要求玩家立即在线时，直接使用对象引用更合适。

`execute` 是 handle 形式的「回到对象所属上下文」入口。解析句柄需要读服务器状态，因此要求全局线程；
动作本身在实体所属上下文执行：

```java
PlayerHandle handle = selection.player(uuid);
handle.execute(() -> handle.health().set(20));
```

如果 Folia 区域回调已经持有实时 `Player`，优先使用
`zero.executors().entity(player).execute(...)`；它省去全局解析步骤，也不会抛 `ZERO-5005`。

## 7. 线程

| 操作 | 线程 |
| --- | --- |
| 工厂调用 | 任意线程 |
| `filter` / `limit` | 任意线程（不执行查询） |
| 实时 Selection 的终端操作 | 全局线程 |
| 实时 Selection 的 `snapshot()` / `first()` | 全局线程 |
| Snapshot 或 Single Selection 读取 | 任意线程 |
| 句柄存在性、解析、操作和属性访问 | 全局线程 |
| 句柄 `uuid()` 和获取访问器 | 任意线程 |

违反线程要求会抛出带有 `ZERO-5005` 的 `ZeroException`。在 Folia 上句柄契约要求的是全局线程，不是
REGION 或 ENTITY affinity。`execute` 在全局线程解析后再排队到实体上下文；持有实时实体的区域工作请改用
`zero.executors().entity(entity)`。

在全局线程冻结成员。交给工作线程之前先复制标识符。快照保留原玩家对象，传入异步报告并不会让这些对象可以安全调用：

```java
SnapshotSelection<Player> captured = selection.playersNear(arena, 16).snapshot();
List<UUID> participantIds = captured.toList().stream().map(Player::getUniqueId).toList();
zero.scheduler().runAsync(() -> report(participantIds));
```

在工作线程内对实时 Selection 调用 `snapshot()` 会抛出 `ZERO-5005`。

## 8. 性能

- 实时 Selection 的每次终端操作都会重新执行查询。先 `count()` 再 `toList()` 会查询两次；需要复用时先创建快照。
- `toList()` 会复制结果，不要在玩家循环中调用。
- 相等比较筛选成本较低；每个元素的权限检查会遍历权限系统。先按距离筛选，再检查权限。
- `limit` 可以减少后续谓词调用次数，但底层查询仍会先收集并排序候选项。
- `loadedChunksNear` 不会加载区块，范围延伸到未加载区域时不会包含那些区块。
- `entitiesNear` 包含玩家。只需要非玩家实体时需另外筛选。
- 每次读取句柄属性都会重新解析对象。如果在同一 tick 内多次使用同一个属性值，先读取一次并保存到局部变量中。

## 9. 常见错误

| 现象 | 原因 | 修复 |
| --- | --- | --- |
| `ZERO-5005` | 在全局线程之外执行了实时查询的终端操作 | 将操作移到全局线程，或先在全局线程创建快照 |
| 查询结果仍包含旧的玩家列表 | 一直在复用先前查询返回的 `List<Player>` | 保留实时选择集或重新获取快照 |
| 玩家重新连接后，代码仍引用旧对象 | 保存了 `Player` 引用 | 改为保存 `PlayerHandle` |
| `NoSuchElementException` | 读取了目标不存在的句柄属性 | 先检查 `isPresent()`，或使用 `ifPresent` |
| 选中的子集不符合预期 | 先执行了 `limit`，再执行 `filter` | 根据目标决定先限制数量还是先筛选 |
| 查询结果缺少部分区块 | 区块尚未加载 | 先加载所需区块，加载后可按需扩大查询半径 |
| 重复执行查询 | 对同一个实时选择集先调用 `forEach`，再调用 `count` | 一次获取快照，后续复用 |

## 10. 验证

1. 向某个位置附近的玩家广播。让一名玩家移出范围后再次广播，检查接收者是否变化。
2. 按权限筛选，确认没有权限的玩家不会收到消息。
3. 对比 `limit().filter()` 和 `filter().limit()` 的结果。
4. 创建快照后移动一名玩家，确认快照中的成员没有变化。
5. 保存一个 `PlayerHandle`，让玩家断开并重新连接，确认同一个句柄仍可找到该玩家。
6. 在异步任务中执行实时选择集的终端操作，确认抛出 `ZERO-5005`。
7. 在 Folia 的区域回调中重复第 6 步。除非先切回全局线程，否则仍应抛出 `ZERO-5005`。

单元测试可以用普通列表验证业务规则，也可以注入一个返回快照的模拟 `SelectionService`。平台测试已覆盖真实的排序与权限行为。插件测试应验证自己的代码如何使用查询结果。

## 11. 后续阅读

- [响应式状态](./signals.md)介绍如何在所选成员变化时更新视图。
- [调度与监听器](./scheduling.md)介绍如何定时查询或在事件发生后查询。
- [Selection API 参考](/docs/api-reference/selection)列出全部方法和属性。
