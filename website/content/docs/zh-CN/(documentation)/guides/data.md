---
title: "数据"
description: "使用内置 JSON 存储来保存实体、查询数据，并在事务中同时更新订单和余额。"
---

内置 JSON 存储适合能整体放入内存的数据，例如家园、商店订单和余额。本指南声明两个表，并在一个事务中同时记录订单和扣除余额。

## 1. 选择任务运行位置

- 在**全局线程**打开表、读写实体、查询和执行事务回调。打开表时会同步读取并解析整个文件。
- 普通 `save` 会立即修改内存。后台只有一个写入器负责持久化脏表。不要假定返回的实体已经写入磁盘。
- `flush()` 和事务提交会等待写入器。关闭时会同步重写所有已打开的表。选择表大小和提交频率时要考虑这项工作。
- 每个目录只能有一个存储实例。第二个同时运行的存储实例会抛出 `ZERO-3106`。

示例使用 `com.ultikits.zero.kernel.data` 中的数据类型。每个 public 类应放在插件包下的独立文件中。

## 2. 声明实体

```java
import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

@Table("orders")
public final class Order extends Entity<String> {

    @Column("player_id")
    private String playerId;

    @Column("item")
    private String item;

    @Column("amount")
    private int amount;

    @Column(value = "reference", unique = true)
    private String reference;

    public Order() {
    }

    public Order(String playerId, String item, int amount, String reference) {
        this.playerId = playerId;
        this.item = item;
        this.amount = amount;
        this.reference = reference;
    }
}
```

打开表前会检查以下元数据：

- 类必须是 public 且非抽象。
- 必须有 public 无参构造器，读取器会使用它。
- 只能继承 `Entity<String>` 或 `Entity<Long>`，不支持其他 ID 类型。
- `@Table` 名称必须符合 `[a-z0-9_]+`。
- 每个 `@Column` 字段必须为非 static、非 transient 且类型受支持。
- 不得声明名为 `id` 的列，标识符由框架隐式管理。

支持的列类型包括 `String`、`boolean`/`Boolean`、`int`/`Integer`、`long`/`Long`、`double`/`Double`、`float`/`Float`、`UUID`、`List` 和 enum。建议使用 `List<String>`，适配器会把元素以字符串写入磁盘。嵌套对象应展开成标量字段。

### 实体标识符

| `Entity<ID>` 类型 | 保存时 ID 缺失的行为 |
| --- | --- |
| `Entity<String>` | 存储实例分配随机 UUID 字符串 |
| `Entity<Long>` | 存储实例分配现有最大 ID 加 1 |

自行设置 ID 时，`save` 会保留它。可用此方式导入旧数据，或创建玩家 UUID 等稳定键。

## 3. 打开 Repository

```java
Repository<Order, String> orders = zero.data(Order.class);
```

首次调用会打开表、加载文件并向存储实例注册，后续调用返回同一个实例。不支持按类型注入 Repository，因为表是按需打开的。可注入 `Zero` 后调用 `zero.data(...)`，或注入 `DataStore` 后调用 `store.repository(...)`。

文件位于 `plugins/UltiShop/data/orders.json`：

```json
{
  "version": 1,
  "table": "orders",
  "rows": [
    { "id": "8f14…", "player_id": "…", "item": "DIAMOND", "amount": 3, "reference": "A-1" }
  ]
}
```

文件格式属于内部实现细节。不要用其他工具解析，也不要在服务端运行时编辑。

## 4. Repository 操作

```java
Order order = orders.save(new Order(playerId, "DIAMOND", 3, "A-1"));

Optional<Order> found = orders.find(order.id());
List<Order> all = orders.findAll();
long total = orders.count();

boolean removed = orders.delete(order.id());
```

| 方法 | 返回值 | 说明 |
| --- | --- | --- |
| `find(id)` | `Optional<T>` | 按 ID 查找 |
| `findAll()` | `List<T>` | 不可修改的实时实体列表 |
| `save(entity)` | `T` | ID 缺失时分配 ID，并返回已存储实例 |
| `delete(id)` | `boolean` | 不存在时返回 false |
| `query(query)` | `List<T>` | 应用条件、排序和窗口 |
| `page(query, index, size)` | `Page<T>` | 对查询窗口分页，页号从 0 开始 |
| `page(index, size)` | `Page<T>` | 对所有行分页 |
| `count()` / `count(query)` | `long` | `count(query)` 忽略 offset/limit |
| `exists(id)` / `exists(query)` | `boolean` | query 形式检查全部匹配项，不受窗口限制 |
| `findFirst(query)` | `Optional<T>` | 遵循排序 |
| `saveAll(entities)` | `List<T>` | 对每项调用 `save` |
| `deleteAll(query)` / `deleteAll()` | `int` | 返回删除数量 |

查询结果是**实时实体**。修改其字段会直接改变存储对象，即使还没有调用 `save`，还可能使索引引用旧值。应构造具有相同 ID 的替代实例并保存。工作线程需要生成报告时，先在全局线程复制必需的不可变字段。

## 5. 查询

`Query` 是不可变对象，用于声明条件、排序和窗口。存储实例总是先筛选、再排序，最后应用 offset 与 limit，与 builder 调用顺序无关：

```java
Query query = Query.where("player_id", playerId)
        .and("amount", Query.Op.GREATER_OR_EQUAL, 2)
        .orderByDesc("amount")
        .limit(10);
```

| Op | 含义 |
| --- | --- |
| `EQUAL` / `NOT_EQUAL` | 相等与不等 |
| `GREATER`、`GREATER_OR_EQUAL`、`LESS`、`LESS_OR_EQUAL` | 数值比较 |
| `IN` | 列值包含于非空且不含 null 的集合 |
| `LIKE` | 忽略大小写的字符串匹配，支持 `%` 和 `_` |

```java
Query.where("item", Query.Op.IN, List.of("DIAMOND", "EMERALD"));
Query.where("item", Query.Op.LIKE, "DIA%");
```

- 第一条相等条件会通过首次使用时构建的索引筛选候选行。没有相等条件的查询会扫描整张表。
- `limit` 和 `offset` 在过滤与排序后应用。
- `count(query)` 统计筛选结果，不考虑查询窗口。
- `page(query, index, size)` 对 `query` 产生的窗口分页。
- 没有 join。两张表对应两个 Repository，并通过事务组合。

## 6. 索引和约束

一个玩家可有多笔订单，但每笔订单的 reference 应唯一：

```java
@Column("player_id")
private String playerId;

@Column(value = "reference", unique = true)
private String reference;
```

JSON 后端会对任意被相等条件查询的列延迟构建索引。`player_id` 无需注解即可索引。设置 `key = true` 会让该列变为唯一，因此同一玩家的第二笔订单会被拒绝。

- 最多一个列可设置 `key = true`，且它要求非 null 值唯一。
- 多个列可分别设置 `unique = true`，保存时会分别检查。
- 不同 ID 的行出现重复非 null 值会抛出 `IllegalArgumentException`。新值通过检查前，旧行会保持不变。

## 7. 事务

事务会为此存储实例中所有已打开的表创建快照。若回调抛错，可撤销一组内存变更：

```java
zero.dataStore().transaction(tx -> {
    orders.save(order);
    wallets.save(wallet);
});
```

- 回调正常返回时提交。
- 回调抛错时回滚内存变更。回滚后存储实例会从快照恢复新的实例，因此应重新查询行。
- `transactionReturning` 可返回一个值。
- 在回调内首次打开的表也会加入事务。
- 事务不能嵌套，再次开启会抛错。
- `commit()` 完成事务、标记已打开的表为脏并等待 `flush()`。等待失败时事务已经结束，重试前先检查文件。

无法使用回调时可手动管理：

```java
try (DataStore.Transaction tx = zero.dataStore().transaction()) {
    orders.save(order);
    tx.commit();
}
```

关闭未完成的手动事务会回滚。存储实例为每张表分别写 JSON 文件，崩溃或磁盘错误可能导致部分表已经持久化、另一些仍未写入。需要对齐多张表时请保留备份，不能仅根据 flush 超时就重试扣款。

## 8. 持久化、flush 与关闭

- 写入先应用到内存并标记表为脏。
- 单一写入器会强制刷新临时文件并请求原子移动。文件系统不支持原子操作时会退回普通替换。
- `flush()` 等待写入器处理完待写入的数据，默认超时时间为五秒。
- `zero.close()` 会同步重写所有打开的表并释放存储实例锁。`dataFlushTimeout` 不限制关闭时间。
- 写入失败可能在 flush 时表现为 `ZERO-3103`，超时为 `ZERO-3104`。检查存储设备和权限。再次 flush 不保证会重试失败写入。
- 损坏文件会改名为 `<table>.json.corrupt-<timestamp>`，表以空状态启动并报告 `ZERO-3102`。隔离文件是证据，不会删除。
- 一个运行中的存储实例独占一个数据目录，第二个实例会报告 `ZERO-3106`。

不要自行调用 `dataStore().close()`，其生命周期由 `Zero` 管理。

## 9. 容量与表结构变更

遵循[容量建议](/docs/advanced/compatibility#6-persistence-and-capacity-json-backend-v1)并测量真实负载。使用代表性数据测试首次打开、查询、事务提交和关闭。不要在遍历玩家的循环中调用 `findAll()`。

v1 不会自动迁移表结构。

- 新增列在旧行中读取为字段默认值。
- 移除列会保留未知 JSON 值，重写时也会保留。
- 重命名的列在迁移数据前会显示为缺失。
- 修改类型必须手动迁移，或由转换逻辑拒绝。

需要共享数据库访问时，应选择独立持久化后端。Zero 内置 JSON 后端，没有 JDBC 迁移工具。

## 10. 记录订单并扣除余额

下面复用第 2 节的 `Order` 实体。新钱包初始有 100 个金币，购买时扣除对应金额并记录订单。物品发放和定价由插件负责。

```java
import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

@Table("wallets")
public final class Wallet extends Entity<String> {
    @Column("balance")
    private long balance;

    public Wallet() {}

    public long balance() {
        return balance;
    }

    public void balance(long value) {
        this.balance = value;
    }
}
```

```java
import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.runtime.Component;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;

@Component
public final class ShopService {
    private final Repository<Order, String> orders;
    private final Repository<Wallet, String> wallets;
    private final DataStore store;

    public ShopService(Zero zero) {
        this.orders = zero.data(Order.class);
        this.wallets = zero.data(Wallet.class);
        this.store = zero.dataStore();
    }

    public void buy(Player player, Material item, int amount) {
        if (!item.isItem() || amount < 1 || amount > 64) {
            throw new IllegalArgumentException("Choose 1 to 64 items");
        }
        String playerId = player.getUniqueId().toString();
        long price = priceOf(item) * amount;
        long balance = wallets.find(playerId).map(Wallet::balance).orElse(100L);
        if (balance < price) {
            throw new IllegalStateException("Not enough coins");
        }

        Wallet updated = new Wallet();
        updated.id(playerId);
        updated.balance(balance - price);
        Order order = new Order(playerId, item.name(), amount, UUID.randomUUID().toString());
        store.transaction(tx -> {
            wallets.save(updated);
            orders.save(order);
        });
    }

    private static long priceOf(Material item) {
        return switch (item) {
            case DIAMOND -> 50;
            case EMERALD -> 30;
            default -> 10;
        };
    }
}
```

通过替代钱包实例更新数据，事务回调前存储对象不会被修改。如果 `orders.save(order)` 在回调内抛错，存储实例会在内存中恢复原余额。

## 11. 常见错误

| 现象 | 原因 | 修复 |
| --- | --- | --- |
| `ZERO-3105` 实体无效 | 缺少 `@Table`、无 public 无参构造器、列类型不支持或声明了 `id` 列 | 修正声明 |
| `ZERO-3101` 表名无效 | 表名含大写、空格或 `-` | 使用 `[a-z0-9_]+` |
| `ZERO-3102` 文件损坏 | JSON 被编辑或截断 | 检查隔离文件并从备份恢复 |
| `ZERO-3106` 存储实例被占用 | 两个插件实例或同目录开启第二个存储实例 | 每个目录只开一个存储实例 |
| 保存时抛出 `IllegalArgumentException` | 唯一列发生冲突 | 选择唯一值或捕获后重试 |
| 关服时数据丢失 | 绕过存储实例或未调用 `close()` | 让 `Zero` 管理生命周期 |
| 查询缓慢 | 缺少相等筛选、排序昂贵或表太大 | 缩小候选集并重新测量 |
| 在循环中调用 `findAll()` | 每个玩家都复制整张表 | 使用带键的 `find` 或 `query` |

## 12. 验证

每项检查都应在使用一次性数据的临时目录中进行：

1. 保存缺少 ID 的实体并 flush，检查生成文件。
2. 重启后确认实体已加载且 `find` 可以返回。
3. 连续保存相同 ID，确认覆盖原行而非重复添加。
4. 触发唯一值冲突，确认该行没有写入。
5. 对同一目录打开第二个存储实例，确认抛出 `ZERO-3106`。
6. 截断 JSON，确认表为空启动、文件被隔离并记录 `ZERO-3102`。
7. 在第一次写入后抛错，确认事务回滚。
8. 删除数据目录，确认下次启动会创建空表。

通过公开存储实例测试 Repository，不要依赖内部 JSON 类。保留一个损坏文件测试和一个事务测试，其余测试可使用 Repository 接口的内存模拟实现。

## 13. 后续阅读

- [菜单与对话框](./menus-and-dialogs.md)：渲染查询结果。
- [响应式状态](./signals.md)：让 UI 与表中数据同步。
- [数据 API 参考](/docs/api-reference/data)：完整方法和运算符。
