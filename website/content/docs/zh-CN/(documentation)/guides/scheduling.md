---
title: "调度与监听器"
description: "为 Bukkit 和 Folia 选择合适的调度线程，管理重复任务、监听器和玩家状态。"
---

Minecraft 以 tick 驱动。Paper 使用单线程模型，Folia 使用区域线程模型。每个调度任务有两个属性：**何时**运行（tick）以及**在哪个线程**运行（全局线程或异步线程）。正确选择两者，往往就是可靠插件和高负载下状态损坏之间的区别。

本指南介绍 `Scheduler`、`@Scheduled`、监听器组件和 `@PlayerCache`，并说明不同任务适合在哪个线程执行。假设你使用过 `BukkitRunnable` 或 `Bukkit.getScheduler().runTaskLater(...)`。

## 1. Tick 与线程

- 20 TPS 时每个 tick 为 50 毫秒。服务端负载较高时，基于 tick 的延迟可能更长。
- **全局线程**是 Paper 主线程，也是 Folia 的全局区域线程。在 Paper 上，实时世界状态、背包、UI、Selection 和 Signal 写入都应使用它。在 Folia 上还要单独检查归属关系。
- **异步线程**是线程池线程，可以执行阻塞 I/O，但不能访问实时服务端状态。
- `Ticks` 表示持续时间，例如 `Ticks.of(20)`、`Ticks.ofSeconds(1.5)`、`Ticks.of(Duration.ofMinutes(1))`。负数会被拒绝。

## 2. Scheduler

```java
Scheduler scheduler = zero.scheduler();

scheduler.sync(() -> player.sendMessage("Scheduled on the global thread."));
scheduler.runLater(Ticks.ofSeconds(2), () -> player.sendMessage("2s"));
scheduler.runRepeating(Ticks.of(20), Ticks.of(20), task -> {
    if (shop.isFull()) {
        task.cancel();
    } else {
        shop.restock();
    }
});
scheduler.runAsync(() -> exportOrders());
scheduler.runAsyncRepeating(Ticks.zero(), Ticks.ofSeconds(30), task -> refreshCache());
```

| 方法 | 线程 | 重复执行 |
| --- | --- | --- |
| `sync(Runnable)` | 尽快调度至全局线程 | 否 |
| `runLater(Ticks delay, Runnable)` | 全局线程 | 否 |
| `runRepeating(Ticks delay, Ticks period, Consumer<TaskHandle>)` | 全局线程 | 是 |
| `runAsync(Runnable)` | 异步线程 | 否 |
| `runAsyncRepeating(Ticks delay, Ticks period, Consumer<TaskHandle>)` | 异步线程 | 是 |

重复任务的周期必须为正数，零和负数会被拒绝。重复操作会收到自己的 `TaskHandle`，可以用它停止任务。`cancel()` 幂等，`isCancelled()` 返回当前状态。

每个任务都归创建它的 `Zero` 实例所有。`zero.close()` 会取消全部任务，无需自行维护 Bukkit task ID 列表。

## 3. 避免重复任务泄漏

下面以 Paper action bar 为例，通过构造器注入 `Scheduler` 和 `Messages`。玩家离开时停止任务：

```java
public void start(Player player) {
    scheduler.runRepeating(Ticks.zero(), Ticks.of(20), task -> {
        if (!player.isOnline()) {
            task.cancel();
            return;
        }
        messages.sendActionBar(player, Text.plain("Coins: " + wallet.balance(player)));
    });
}
```

避免泄漏的常用规则：

- 任务失去意义时取消，例如菜单关闭、玩家离线或竞技场结束。
- 不要捕获不会使用的 `Menu` 或 `Button`。捕获 ID 并在需要时查询对象。
- 每个会话状态优先存放在组件字段中，在 `onClose` 或 `@PreDestroy` 中清理。
- 内置 scheduler 会记录重复操作抛出的 `RuntimeException`，并保持任务运行。应在操作内处理预期失败，无法恢复时取消任务。

## 4. 异步工作和切回线程

```java
@Subcommand("export")
@Async
public void export(CommandSender sender) {
    Path file = writeCsv();                       // blocks; no server state
    scheduler.sync(() -> sender.sendMessage("Wrote " + file));
}
```

命令以外的工作也使用相同模式：

```java
scheduler.runAsync(() -> {
    List<Order> loaded = loadLargeFile();         // safe
    scheduler.sync(() -> orders.saveAll(loaded)); // repository writes on the global thread
});
```

`ExecutionService` 把「切回哪个上下文」表达成数据，而不是嵌套闭包。`thenOn` 显式选择目标上下文，在
Paper 与 Folia 上行为一致：

```java
ExecutionService executors = zero.executors();

executors.async(() -> loadLargeFile())
        .thenOn(executors.global(), loaded -> orders.saveAll(loaded))
        .onError(failure -> zero.logger().log(Level.WARNING, "Import failed", failure));

executors.async(() -> database.loadProfile(player.getUniqueId()))
        .thenOn(player, profile -> player.sendMessage("Level: " + profile.level()));
```

第二条链回到玩家所属上下文：Paper 上是主线程，Folia 上是拥有该玩家的区域。`onError` 在产出上下文
运行；需要操作玩家时请显式转交。`Scheduler` 仍适合 fire-and-forget 的 tick 和重复任务；
`Executor.execute` 永远排队，不会就地执行。

不要在 worker 线程访问实时玩家、世界状态、UI、Repository、实时 Selection 查询或 Signal 写入。
State Signal 可以在 worker 线程读取已发布快照。导出玩家或订单列表前，先复制需要的字段。不要把可变
服务端对象交给 worker。Repository 写入应使用 `executors.global()`，而不是玩家所属区域。

## 5. 在组件上使用 `@Scheduled`

组件可以声明无参的 `@Scheduled` 方法：

```java
@Component
public final class Restock {
    private final ShopService shop;

    public Restock(ShopService shop) {
        this.shop = shop;
    }

    @Scheduled(delay = 20, period = 200)
    void restock() {
        shop.restock();
    }
}
```

| 成员 | 含义 |
| --- | --- |
| `period` | 固定 tick 周期 |
| `periodKey` | 通过 `ZeroBuilder.scheduleTicks` 解析的 provider key |
| `delay` | 固定初始延迟 tick 数 |
| `delayKey` | 延迟对应的 provider key |
| `async` | 在异步线程而非全局线程运行 |

`period` 和 `periodKey` 必须且只能指定一个。`delay` 与 `delayKey` 不能同时指定。方法应无参数，带参方法会在 scheduler 调用时失败。方法可以为 private，但不能是 static，因为 static 方法不属于组件实例。

### 根据配置调整周期

```java
@Override
protected void configure(ZeroBuilder builder) {
    builder.scheduleTicks("shop.restock-ticks", zero -> zero.config(ShopConfig.class).restockTicks());
}
```

```java
@Scheduled(periodKey = "shop.restock-ticks")
void restock() { ... }
```

在配置类中添加 `restockTicks()` getter，返回正整数。provider 会收到当前运行的 `Zero` 实例，并在启动及调用 **`zero.reload()`** 时执行。重载会从新周期的起点重新启动按 key 绑定的任务。provider 在重载时失败，则旧调度保持生效，问题写入 `ReloadReport`。单独调用 `config.reload()` 不会重新安排任务。

既未使用 `periodKey` 也未使用 `delayKey` 的任务会保留已有调度。

### `@Scheduled` 方法异常

scheduler 会记录 `scheduled method failed` 并保持任务运行。异常不会停止组件或插件。应在方法中捕获预期失败并记录领域消息，避免异常每 20 tick 重复出现而没有处理。

## 6. 监听器也是组件

实现 Bukkit listener 接口的组件会自动注册：

```java
@Component
public final class JoinListener implements Listener {
    private final Messages messages;
    private final Scheduler scheduler;

    public JoinListener(Messages messages, Scheduler scheduler) {
        this.messages = messages;
        this.scheduler = scheduler;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        scheduler.runLater(Ticks.ofSeconds(1), () -> {
            if (player.isOnline()) {
                messages.send(player, messages.key("shop.welcome"));
            }
        });
    }
}
```

- 不需要调用 `Bukkit.getPluginManager().registerEvents(...)`。容器会注册实例，并在关闭时注销。
- 监听器和其他组件一样支持构造器注入。
- 按照平常方式使用事件优先级，库不会改变优先顺序。
- 监听器抛出的异常会由事件系统记录。保持处理器精简并做好防御性检查。

### 临时监听器

组件监听器与插件同寿。只需要处理**下一次**匹配事件时，改用临时监听器，不必给组件增加状态：

```java
ZeroListener listener = zero.listener(PlayerInteractEvent.class)
        .ignoreCancelled(true)
        .filter(event -> event.getPlayer().equals(target)
                && event.getAction() == Action.RIGHT_CLICK_BLOCK)
        .expiresAfter(Ticks.ofSeconds(30))
        .eventHandler(event -> {
            target.sendMessage(Component.text("Block selected."));
            return true; // 处理完本次事件后注销
        })
        .build();
listener.register();
```

- `zero.listener(...)` 返回 builder；`build()` 生成句柄，`register()` 安装。`listen(handler)`
  一步完成构建和注册。
- 先执行 filter。被拒绝的事件不会注销监听器。
- handler 返回 `true` 表示处理完本次事件后移除监听器；返回 `false` 则继续监听。
- `priority` 和 `ignoreCancelled` 直接对应 Bukkit 的概念。被 `ignoreCancelled` 跳过的事件不计为已处理。
- `expiresAfter(Ticks)` 在期限内没有处理到事件时自动注销。
- `register()` 必须在全局线程执行（`ZERO-5001`）。`unregister()` 和 `isRegistered()` 可在任意线程调用。
  filter 和 handler 运行在事件线程，异步事件即异步线程。
- filter 或 handler 抛出的异常会被记录并忽略，监听器保持注册。
- `zero.close()` 会注销仍在注册状态的全部临时监听器；关闭后再使用会抛出 `ZERO-5002`。
- 临时监听器不是组件：不会被注入，也不持有字段。长期状态请放在组件中。

## 7. `@PlayerCache`

每玩家映射不能无限增长：

```java
@Component
public final class Sessions {
    @PlayerCache
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public Session of(Player player) {
        return sessions.computeIfAbsent(player.getUniqueId(), id -> new Session());
    }
}
```

支持的集合形式：

- `Map<UUID, ?>`：玩家离线时移除对应条目。
- `Set<UUID>`：玩家离线时移除 UUID。
- `Map<?, UUID>`：玩家离线时移除值为该 UUID 的所有条目。

字段必须是已初始化、可变、非 static，且不要标注 `@Autowired`。组件存续期间始终使用同一个集合引用。如果被移除的值或键实现 `AutoCloseable`，会在移除后关闭它；关闭失败会记录日志，但不会阻止清理其他条目。`Map<UUID, SignalScope>` 是 per-player 响应式状态的推荐模式。

`@PlayerCache` 只管理内存状态。玩家数据持久化属于 data slice，不由该注解负责。

## 8. Folia

公共 `Scheduler` 会把 `sync`、`runLater` 和 `runRepeating` 映射至 Folia 全局区域 scheduler，把 `runAsync*` 映射至异步 scheduler。`zero.executors()` 在此基础上提供区域和实体上下文：
`region(location)` 拥有创建时捕获的区块，`entity(entity)` 跟随单个实体。`global()` 是全局区域线程，
并不拥有任意玩家、区块或背包。

事件处理器可能运行在区域线程。`sync` 会切换到全局区域，适用于更新没有区域绑定副作用的共享 Signal
等全局工作。玩家或世界操作请使用 `executors.entity(player)` 或 `executors.region(location)`，并阅读
[Folia 与区域调度](../advanced/folia-and-regions.md)，不要直接照搬 Paper 示例。entity executor 只授予
该实体的区域，不会让全局状态或另一个玩家的背包变得安全。

## 9. 常见错误

| 现象 | 原因 | 修复 |
| --- | --- | --- |
| 调度时抛出 `IllegalArgumentException` | 延迟为负数，或重复周期不是正数 | 使用正数 `Ticks` |
| `@Scheduled` 抛出 `ZERO-4103` | 调度声明或 provider 无效 | 提供一个正周期或已注册的 `periodKey` |
| 竞技场结束后任务仍运行 | 没有取消条件 | 在结束事件或玩家离开时取消 |
| `ConcurrentModificationException` | 遍历 live collection 时任务同时修改 | 遍历前先创建快照 |
| 工作运行在线程不正确 | 使用 `runAsync` 访问世界状态 | 用 `thenOn(executors.entity(player), ...)` 或 `thenOn(executors.global(), ...)` 切回；不要假定 Folia 上所有玩家共享全局线程 |
| 重载后周期没有变化 | 使用固定 `period` | 使用 `periodKey` |
| 玩家离开后状态泄漏 | 使用普通 map 而非 `@PlayerCache` | 添加 `@PlayerCache` 或在离开时手动移除 |
| 临时监听器一直不停止 | handler 对所有事件都返回 `false` | 匹配事件后返回 `true`，或调用 `unregister()`，或设置 `expiresAfter(...)` |

## 10. 验证

1. 调度一次性任务，检查它只在主线程执行一次。
2. 调度重复任务并从任务内部取消，确认任务停止。
3. 在测试中的重复操作抛出 `RuntimeException`，确认后续 tick 仍会运行。
4. 使用 fake runtime 记录 worker 执行和 `sync` 回调的线程 affinity。
5. 修改配置周期并调用 `zero.reload()`，确认新周期生效。
6. 玩家加入后离开，确认 `@PlayerCache` 条目消失且 `AutoCloseable` 值已关闭。
7. 在 Folia 上区分全局 scheduler 回调和区域事件处理器。
8. 在 `executors().async()` 提交后用 `thenOn(player, ...)` 回到玩家上下文；在完成前移除玩家，确认回调
   被跳过。
9. 卸载世界后向 `executors().region(location)` 提交，确认得到 `ZERO-5006`；关闭实例后再次提交，确认
   得到 `ZERO-5002`。
8. 构建一个临时监听器，连续触发两次事件，确认 handler 只执行一次；关闭实例后确认监听器不再执行。

## 11. 后续阅读

- [响应式状态](./signals.md)：状态变化时更新菜单。
- [数据](./data.md)：任务背后的异步持久化。
- [运行时 API 参考](../../api-reference/runtime.mdx)：scheduler、tick 和注解。
