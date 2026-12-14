---
title: "响应式状态"
description: "用 Signal 表示会话状态，推导值并在状态变化时更新界面。"
---

商店菜单可以显示物品剩余库存。可写信号（Signal）保存数量，计算信号（Computed）据此判断是否售罄，副作用（Effect）在库存变化时更新玩家视图。本指南把库存、可重载的数量上限和菜单会话串在一起。

## 1. 跟踪变化

注入 `SignalScope` 或从 `zero.signals()` 获取，并在全局线程执行：

```java
Signal<Integer> stock = signals.state(10);
ReadOnlySignal<Boolean> soldOut = signals.computed(ref -> stock.get() <= 0);

signals.effect(ref -> {
    if (ref.watch(soldOut)) {
        logger.info("Sold out");
    }
});
```

`stock` 是数据源，`soldOut` 是派生值。effect 会立即运行一次，并在 `stock` 使 `soldOut` 失效后再次运行。数量从 10 变成 9 时，虽然 `soldOut` 仍为 false，effect 还是会运行。若只关心状态边沿变化，应在 effect 中比较上次和当前值。重复写入 9 会被 state Signal 抑制。

## 2. 三种节点

| 节点 | 创建方法 | 是否可变 | 读取方式 |
| --- | --- | --- | --- |
| State | `signals.state(value)` | 是，可用 `set` / `update` | 任意线程读取最后发布的值 |
| Computed | `signals.computed(ref -> ...)` | 否 | 全局线程，惰性计算并缓存 |
| Effect | `signals.effect(ref -> ...)` | — | 创建时立即运行，之后由变化触发 |

`Signal<T>` 是可写 State 节点，`ReadOnlySignal<T>` 是提供给消费者的只读视图。由于类型满足 `Signal extends ReadOnlySignal`，可以在类内部保留可写引用，只公开只读视图。

```java
@Component
public final class Stock {
    private final Signal<Integer> value;
    private final ReadOnlySignal<Integer> view;

    public Stock(SignalScope signals) {
        this.value = signals.state(10);
        this.view = value.asReadOnly();
    }

    public ReadOnlySignal<Integer> view() {
        return view;
    }

    public void remove(int amount) {
        if (amount <= 0) throw new IllegalArgumentException("Amount must be positive");
        value.update(current -> Math.max(0, current - amount));
    }
}
```

## 3. State 与相等性

```java
Signal<Integer> count = signals.state(0);
count.set(1);
count.update(current -> current + 1);
```

- 新值与当前值相等时不会使依赖失效。默认使用 `Objects.equals`。需要自定义规则时，可向 `signals.state(initial, equality)` 传入 `BiPredicate<T, T>`，例如按 record ID 判断。
- 信号值不能为 `null`。这样可以防止副作用读取空值时抛出异常。
- 不要原地修改存储在 Signal 中的对象。应替换整个对象，否则图无法观察到可变列表内部的变化。

## 4. Computed 派生值

`computed` 会惰性计算并缓存结果：

```java
ReadOnlySignal<Integer> total = signals.computed(ref ->
        ref.watch(price) * ref.watch(quantity));

int now = total.get();   // computes once
int again = total.get(); // cached
```

- 首次读取时计算，依赖变化前的后续读取都使用缓存。
- 求值期间调用 `get()` 会登记依赖，`peek()` 只读取而不跟踪。
- 计算必须纯净。computed 中写 Signal 会抛出 `ZERO-4204`。
- 计算创建的资源可用 `ref.onDispose(...)` 清理。重新计算前和节点释放时都会执行 cleanup。
- computed Signal 必须在全局线程读取。

少量使用 `peek()`。effect 中某个读取不应触发重跑时它很有用；需要建立依赖时则不要使用它。

## 5. Effect 与批处理

```java
Subscription subscription = signals.effect(ref -> {
    int stock = ref.watch(stockSignal);
    if (stock == 0) {
        logger.info("Sold out");
    }
});
```

- 创建后会立即在全局线程运行，此后每个已读取的 Signal 变化都会触发。
- effect 内的写入会在外层调用返回前稳定下来。
- `ref.onDispose(...)` 为本次求值注册 cleanup。
- 返回的 `Subscription` 可释放 effect，`dispose()` 幂等。
- 首次运行失败会抛出 `ZERO-4205` 并释放 effect。后续失败会报告给 scope failure handler，但 effect 仍保留订阅。
- effect 中不能创建节点、关闭 scope 或释放 subscription，这些操作会抛出 `ZERO-4204`。
- 若 effect 持续互相触发，更新保护会在 100 轮后停止并报告 `ZERO-4206`。应修复图中的循环，不要尝试绕过上限。

将相关写入放进 batch，让观察者只看到稳定状态：

```java
signals.batch(() -> {
    stock.set(stock.get() - amount);
    revenue.update(current -> current + amount);
});
```

batch 内的读取立即看到各次写入，effect 会在最外层 batch 结束时运行一次。嵌套 batch 也只在最外层结束时结算。

## 6. Scope 与所有权

**Scope** 拥有创建于其中的节点。根 scope 在首次注入或 accessor 调用时创建。`Zero.close()` 会在组件的 `@PreDestroy` 回调后释放它：

```java
SignalScope root = zero.signals();
SignalScope cart = root.fork("cart-" + playerId);
try (cart) {
    // nodes created from `cart`
}
```

- 子 scope 可以依赖自身或任一祖先（含父 scope）的 Signal。
- 依赖子节点、兄弟节点或无关图中的节点会抛出 `ZERO-4201`。
- 关闭子 scope 不会关闭父 scope；关闭父 scope 时会先关闭子节点。
- scope 关闭后继续使用节点会抛出 `ZERO-4203`。
- `fork()` 名称只用于错误消息，不是唯一键。

常见模式是使用一个根 scope，并按玩家或竞技场创建子 scope。`@PlayerCache` 可自动关闭玩家 scope：

```java
@Component
public final class Carts {
    private final SignalScope root;
    @PlayerCache private final Map<UUID, SignalScope> scopes = new ConcurrentHashMap<>();

    public Carts(SignalScope root) {
        this.root = root;
    }

    public SignalScope of(Player player) {
        return scopes.computeIfAbsent(player.getUniqueId(),
                id -> root.fork("cart-" + id));
    }
}
```

`Map<UUID, SignalScope>` 正是 `@PlayerCache` 支持的类型。玩家离开时会移除映射，并关闭 `AutoCloseable` 值。

## 7. 异步加载

```java
AsyncSignal<List<String>> names = signals.async(
        zero.scheduler(),
        this::readNamesFromFile);

List<String> visible = names.get().valueOrElse(List.of());
// Later, when the file changes, call names.refresh() on the global thread.
```

- `signals.async(scheduler, loader)` 会立即在异步线程启动 loader。
- 结果会发布到全局线程。
- `AsyncSignal<T>` 是 `ReadOnlySignal<AsyncValue<T>>`。`get()` 返回当前的 `AsyncValue.Loading`、`Data` 或 `Error`。
- 新加载进行时，`get().previousValue()` 会保留上一次成功结果，避免界面闪为空。
- `refresh()` 会取代正在执行的加载，迟到结果会丢弃。
- 关闭 scope 后停止投递结果。
- loader 可以读取外部文件。Bukkit 对象和 Zero Repository 调用应留在拥有它们的服务端线程，发布不可变结果。

```java
ReadOnlySignal<AsyncValue<List<String>>> value = names;
signals.effect(ref -> {
    AsyncValue<List<String>> current = ref.watch(value);
    if (current.isLoading()) {
        logger.fine("Reloading names");
    } else if (current.error().isPresent()) {
        logger.warning("Name load failed: " + current.error().get().getMessage());
    }
});
```

## 8. 线程与失败

| 操作 | 线程 |
| --- | --- |
| 创建 scope、state、computed、effect、fork 和 batch | 全局线程 |
| `Signal.set` / `update` | 全局线程 |
| State `get`（快照） | 任意线程 |
| Computed `get`、effect body | 全局线程 |
| `AsyncSignal.refresh` | 全局线程 |
| 异步 loader | 异步线程 |
| `isClosed` | 任意线程 |

常见代码：

| 代码 | 含义 |
| --- | --- |
| `ZERO-4201` | 依赖后代、兄弟或外部 Signal |
| `ZERO-4202` | 在全局线程以外操作图 |
| `ZERO-4203` | 释放后继续使用 |
| `ZERO-4204` | 求值或 batch 内操作违规，例如 computed 写入或 effect 创建节点 |
| `ZERO-4205` | effect 或 cleanup 失败 |
| `ZERO-4206` | 更新 100 轮后仍未稳定 |
| `ZERO-4207` | 关闭 scope 时 cleanup 失败 |

## 9. 在菜单和重载中集成

在 Paper 上，给每个打开的菜单创建一个子作用域。在副作用中读取**共享的库存信号**。如果把当前库存值复制到新信号中，菜单将无法收到后续库存更新。

```java
import com.ultikits.zero.api.item.Items;
import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.api.ui.Menu;
import com.ultikits.zero.api.ui.UiService;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.text.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

@Component
public final class StockMenu {
    private final SignalScope root;
    private final UiService ui;

    public StockMenu(SignalScope root, UiService ui) {
        this.root = root;
        this.ui = ui;
    }

    public void open(Player player, ReadOnlySignal<Integer> stock) {
        SignalScope view = root.fork("stock-" + player.getUniqueId());
        try {
            ui.open(player, menu(stock.peek(), view));
            view.effect(ref -> {
                int remaining = ref.watch(stock);
                if (player.isOnline() && ui.isOpen(player)) {
                    ui.update(player, menu(remaining, view));
                }
            });
        } catch (RuntimeException failure) {
            view.close();
            throw failure;
        }
    }

    private Menu menu(int remaining, SignalScope view) {
        var icon = Items.builder(Material.DIAMOND)
                .name(Text.plain("In stock: " + remaining)).build();
        return Menu.builder(Text.plain("Shop"), 1)
                .button(0, 4, icon, p -> p.sendMessage("Stock: " + remaining))
                .onClose(p -> view.close())
                .build();
    }
}
```

将第 2 节的 `Stock` 和这里的 `StockMenu` 注入命令，并调用 `stockMenu.open(player, stock.view())`。副作用注册后会立即执行一次。关闭通知只会发送给当前菜单，因此每次调用 `update` 时都要给新菜单设置关闭钩子。玩家关闭菜单、离线或通过 `open` 切换到另一个菜单时，这个钩子会释放子作用域。关服时，根作用域会清理所有剩余的子作用域。

配置模型可注入 `SignalScope`，在构造器中创建 Signal，在 `onBound` 发布文件值，并在 `onReload` 再次发布：

```java
@ConfigFile("limits.yml")
public final class ShopLimits extends ConfigModel {
    @Entry @Range(min = 1, max = 64)
    private int maxItems = 16;
    private final Signal<Integer> capacity;

    public ShopLimits(SignalScope root) {
        capacity = root.state(maxItems);
    }

    @Override protected void onBound() { capacity.set(maxItems); }
    @Override protected void onReload() { capacity.set(maxItems); }

    public ReadOnlySignal<Integer> capacity() { return capacity.asReadOnly(); }
}
```

校验失败时不会调用钩子。如果钩子本身抛出异常，模型中已经写入新值。报告成功前请检查[重载报告](./configuration.md)。

## 10. 常见错误

| 现象 | 原因 | 修复 |
| --- | --- | --- |
| Effect 不再运行 | 对象被原地修改 | 使用 `set` 替换对象 |
| `ZERO-4202` | 在全局线程外写入或读取 computed | 用 `scheduler.sync` 切回 |
| Computed 中出现 `ZERO-4204` | 计算中写入 Signal | 将写入移到 effect 或命令 |
| Effect 中出现 `ZERO-4204` | 在 effect 中创建节点或关闭 scope | 在外部创建节点并用 `onDispose` 清理 |
| `ZERO-4201` | 子 scope 依赖兄弟或后代 | 在同 scope 或祖先 scope 中建立依赖 |
| `ZERO-4206` | 两个 effect 持续互相触发 | 用 `peek()` 读取非依赖值，或重新组织图 |
| 玩家数据泄漏 | 子 scope 未关闭 | 使用 `@PlayerCache Map<UUID, SignalScope>` |
| UI 文本过期 | effect 只更新缓存，没有重新渲染 | 状态变化后更新菜单或物品 |

## 11. 验证

单元测试可通过显式线程守卫创建 scope：

```java
SignalScope scope = SignalScope.create(() -> true, failure -> fail(failure));
Signal<Integer> value = scope.state(1);
ReadOnlySignal<Integer> doubled = scope.computed(ref -> ref.watch(value) * 2);
AtomicInteger seen = new AtomicInteger();

Subscription effect = scope.effect(ref -> seen.set(ref.watch(doubled)));
value.set(2);

assertEquals(4, seen.get());
effect.dispose();
scope.close();
```

服务端测试检查项：

1. 修改源 Signal，确认 effect 运行一次。
2. 批处理两次写入，确认 effect 只运行一次。
3. 关闭子 scope，确认节点抛出 `ZERO-4203`。
4. 玩家离开并清理缓存 scope，确认 `isClosed()`。
5. 重载驱动 Signal 的配置，确认视图发生变化。
6. 从异步线程写入，确认出现 `ZERO-4202`。

## 12. 何时不使用 Signals

- 需要持久化而非通知时，使用 data slice。
- 只需计算一次时，调用普通方法。
- 需要轮询外部系统时，调度任务更简单。
- 需要跨插件共享状态时，Zero 按设计不提供全局 Signal 图。

Signals 适用于插件内多个位置都要读取、并且会在会话期间变化的状态。只有一个方法读取时，普通字段更易理解。

## 13. 后续阅读

- [调度与监听器](./scheduling.md)：为 Signal 提供定时输入。
- [菜单与对话框](./menus-and-dialogs.md)：重新渲染视图。
- [Signals API 参考](../../api-reference/signals.mdx)：完整方法与工厂。
