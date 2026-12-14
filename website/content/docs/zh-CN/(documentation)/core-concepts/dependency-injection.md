---
title: "组件与依赖注入"
description: "了解组件发现、构造器注入、生命周期回调、内置服务与玩家状态清理。"
---

每个已声明的 `@Component` 或 `@Service` 在运行中的 `Zero` 实例内只有一个对象。通过构造器注入依赖，测试就能直接创建这个服务。实体仓库由数据存储提供，数据存储需要实体类来确定对应的数据表。

```java
@Service
public final class ShopService {
    private final Repository<Order, String> orders;

    public ShopService(DataStore store) {
        this.orders = store.repository(Order.class);
    }

    public long orderCount() {
        return orders.count();
    }
}
```

这里的 `Order` 是插件定义的 `@Table` 类，并继承 `Entity<String>`。首次访问仓库时会在全局线程加载数据表。如果服务很少用到这张表，可以保留数据存储，并在首次需要时再请求仓库。

## 会发现哪些类

`ZeroPlugin` 会扫描插件描述文件中主类所在的包及其子包。可以通过 `configure` 添加其他包或单独声明类。

```java
@Override
protected void configure(ZeroBuilder builder) {
    builder.scan("com.example.shared")
           .component(ShopService.class)
           .command(ShopCommand.class)
           .config(ShopConfig.class);
}
```

普通 `JavaPlugin` 也可以在调用 `enable()` 前，通过 `Zero.builder(this, PaperPlatform.create(this))` 声明同样的内容；实现 `PlatformFactory` 时也可以使用 `Zero.builder(this)`。扫描会检查插件 JAR 或类目录。若依赖项被打入插件 JAR，且位于匹配的包前缀下，也可能被扫描。建议使用范围尽量小的包前缀。同一类以相同角色被多次发现时会合并。显式声明时也请使用具体的顶层类。扫描会跳过嵌套类，显式声明嵌套类则会被拒绝。

## 如何解析注入点

1. **选择构造器。** 最多只能在一个构造器上标注 `@Autowired`。若没有标注，Zero 会选择唯一构造器，或者在存在多个构造器时选择无参构造器。不能选择私有构造器。构造器参数均为必需项。
2. **按类型解析。** 对于组件，Zero 会查找可赋值给目标类型的类。每个组件的默认优先级为零。唯一的最高 `@Priority` 实现会胜出。如果优先级并列、存在多个匹配的外部服务，或同时匹配外部服务与组件，会产生 `ZERO-4102`。
3. **需要时按名称选择。** 在组件类上标注 `@Name("primary")`，并在匹配的构造器、方法参数或字段上使用相同注解。组件集合中的名称应保持唯一。
4. **注入成员。** 构造完成后，Zero 会先设置 `@Autowired` 字段，再调用已标注的方法。字段必须是可变实例字段。带有 `@Autowired(required = false)` 的字段若缺少未命名依赖，会保留初始值。方法参数均为必需项。
5. **运行生命周期回调。** 注入完成后调用 `@PostConstruct`。回调失败会回滚启动。关闭时按创建顺序的逆序调用 `@PreDestroy`。这两类回调都不接受参数。

循环依赖会产生 `ZERO-4101`。可将双方共享的操作移到第三个服务，并由两个构造器共同依赖该服务。遇到缺失 Bean（`ZERO-4103`）时，请先检查扫描前缀、注解和显式声明，再考虑修改构造器。

## 内置依赖

| 注册时机 | 可注入类型 |
| --- | --- |
| 宿主和运行时，在启动时可用 | `JavaPlugin`、`Logger`、`Zero`、`RuntimeBackend`、`Scheduler` |
| 首次使用时初始化的服务 | `Messages`、`TextBackend`、`ItemRenderer`、`UiService`、`SelectionService`、`SignalScope`、`DataStore` |
| 已绑定配置 | 启动前声明或扫描到的具体 `@ConfigFile` 类 |

只注入 `Messages` 不会打开 UI 或数据存储。需要仓库时，请请求 `DataStore` 或 `Zero`。注入点的泛型参数不能单独确定数据表。请将 `@ConfigFile` 模型与组件分开。初次绑定值请使用 `onBound()`，后续更新请使用 `onReload()`。

## 状态与定时任务

单例组件可以持有按玩家划分的状态。在组件整个生命周期内，应保持集合已初始化且引用稳定。

```java
@Component
public final class ShopSessions {
    @PlayerCache private final Map<UUID, SignalScope> sessions = new ConcurrentHashMap<>();
    private final SignalScope root;

    public ShopSessions(SignalScope root) {
        this.root = root;
    }

    public SignalScope session(UUID playerId) {
        return sessions.computeIfAbsent(playerId, id -> root.fork("shop-" + id));
    }
}
```

请在全局线程调用 `session`。玩家退出时，`@PlayerCache` 会清除 UUID 键、集合条目或匹配的映射值。对于 `Map<UUID, ?>`，被移除的 `AutoCloseable` 值会关闭。对于 `Map<?, UUID>`，会关闭对应的键。第三种受支持的结构是 `Set<UUID>`。静态字段、同时标注 `@Autowired` 的字段和不受支持的结构会产生 `ZERO-4104`。如果手动移除会话，请自行关闭它。在 Folia 上使用线程受限资源时，还需考虑退出事件回调所在的线程。

受管理的组件也可以持有周期性回调。

```java
@Component
public final class Heartbeat {
    @Scheduled(delay = 20, period = 200)
    void tick() {
        // 每 200 tick 在全局线程执行一次。
    }
}
```

有关由提供器控制的间隔，请参阅[调度指南](../guides/scheduling.md)。有关子作用域的生命周期，请参阅[响应式状态](../guides/signals.md)。
