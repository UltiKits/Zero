---
title: "从 UltiTools 迁移"
description: "逐项把 UltiTools 模块迁移到 UltiKits Zero，并规划数据导入和行为验证。"
---

逐项将 UltiTools 模块迁移到 UltiKits Zero。本指南针对当前仓库中的 Zero API，并取代原始设计文档的附录 B。已经使用 Zero 的插件请参阅[升级记录](../../development/deprecation.md)。

## 规划迁移

1. 盘点模块中的命令、监听器、配置路径、语言文件、存储 ID、服务和宿主集成。保留原插件、配置和数据的工作副本。
2. 从[独立 Paper 插件](../getting-started/installation.md)或[已有 JavaPlugin](../getting-started/progressive-adoption.md)开始。构建依赖和运行时 distribution 必须匹配。所有依赖宿主的调用迁移完成前，不要移除宿主依赖。
3. 先迁移一条命令、其配置和一个服务。为命令根和监听器指定唯一所有者，避免重复注册。使用复制的数据在隔离服务端上测试。
4. 分别以控制台和玩家身份验证行为。检查权限拒绝、重载失败、正常停止与重启，以及重启后的存储值，确认后再切换线上流量。

## API 对照

下表以 Zero `0.9.0` 为目标版本：

| UltiTools | Zero `0.9.0` |
| --- | --- |
| `UltiToolsPlugin` / `@UltiToolsModule` | 继承 `ZeroPlugin` 以自动扫描并管理关闭流程，或在普通 `JavaPlugin` 上调用 `Zero.builder(this, PaperPlatform.create(this))`（也可以实现 `PlatformFactory` 并保留 `Zero.builder(this)`） |
| `UltiToolsAPI.connect(this)` | 不需要连接；每个插件各有一个 `Zero` 实例 |
| `@Service` / `@Component` / `@Autowired` | 同名注解，位于 `com.ultikits.zero.kernel.runtime` |
| `@CmdExecutor` / `@CmdMapping` / `@CmdParam` | `@Command` / `@Subcommand` / `@Arg` |
| `@CmdSender` | 可选 `@Sender`；`CommandSender` 子类型参数也会推断为发送者 |
| `@CmdTarget(PLAYER/CONSOLE/BOTH)` | 使用 `Player` / `ConsoleCommandSender` / `CommandSender` 参数 |
| `@ConfigEntity` / `@ConfigEntry` | `@ConfigFile` / `@Entry` |
| `BaseDataEntity<String>` | `Entity<String>`，JSON 自增 ID 可用 `Entity<Long>` |
| `DataOperator<T>` | 通过 `zero.data(Class)` 获取 `Repository<T, ID>` |
| `Query.eq/ne/gt/lt/gte/lte/in` | 使用 `Query.where/and(column, op, value)` 和 `Query.Op`；`first()` 对应 `Repository.findFirst(query)`，`exists()` 对应 `exists(query)` |
| `Query.orderByDesc(column)` | `Query.orderByDesc(column)` 或 `orderBy(column, false)` |
| `Query.like(column, value)` 的 `START`、`END`、`CONTAINS` | `Query.Op.LIKE` 配合 `value%`、`%value` 或 `%value%`；忽略大小写，`_` 匹配一个字符 |
| `Query.limit(n)` / `Query.offset(n)` | 方法保留；窗口在排序后、`Repository.page` 前应用 |
| `@CmdCD(seconds)` | `@Cooldown(seconds)` |
| `@CmdCD(config = X.class, key = "cooldowns.buy")` | `@Cooldown(key = "cooldowns.buy")`，并通过 `builder.cooldown("cooldowns.buy", () -> config.buyCooldown())` 注册 provider |
| `@UsageLimit(SENDER/ALL)` | `@UsageLimit(UsageLimit.Scope.SENDER)` 或 `@UsageLimit(UsageLimit.Scope.ALL)`；包含控制台且并发时拒绝，不会阻塞 |
| `@ConfigConverterFor` | `builder.converter(MyType.class, new MyConverter())`；转换器作用于标量及集合元素 |
| `ConfigEntity.save()` | `ConfigModel.save()`；会先校验并保留注释和未知键 |
| `@PlayerCache` | 同一注解，支持 `Map<UUID, ?>`、`Set<UUID>` 和 `Map<?, UUID>`；只管理内存，没有 `saveBeforeRemove` |
| `UltiToolsAPI.reload(this)` / `ReloadReport` | `zero.reload()` 返回 `api.runtime.ReloadReport` |
| `ItemStackUtils.serialize/deserialize` | `Items.encode/encodeAll/decode/decodeAll` |
| `Menu` 点击类型回调 | `Button.of(icon, (player, kind) -> ...)` |
| `SlotUtils.toSlotIndex(row, col)` / 声明式网格布局 | `Menu.Builder.button(row, column, ...)` 和 `fillBorder(...)` |
| `ItemSpec.Builder#data(Valued)` / `data(NonValued)` | 方法保留；组件会应用于渲染结果，但不写入 JSON 快照 |
| `DataOperator#transaction(Callable<R>)` | `zero.dataStore().transactionReturning(tx -> ...)`；`Consumer` 形式仍是单独方法 |
| `Menu#refresh` | `zero.ui().update(player, menu)`；行数需相同，标题变化需重新打开 |
| 点击后刷新菜单 | `Button.refresh(icon, player -> zero.ui().update(player, next))`；`Button.of` 仍会先关闭菜单 |
| 分页背包 | `PagedMenu.builder(title, rows, entries)`，最后一行保留为导航栏 |
| `Menu.Builder.fill(...)` | 方法保留；填充按钮不会执行操作，点击后菜单保持打开 |
| 菜单关闭/清理回调 | `Menu.Builder.onClose(Consumer<Player>)` |
| 表单取消处理 | `Form.Builder.onCancel(Consumer<Player>)` |
| 会话检查 | `zero.ui().isOpen(player)` / `current(player)` |
| `plugin.getConfig(Class)` | `zero.config(Class)` |
| `TransactionManager` / `@Transactional` | `zero.dataStore().transaction(tx -> ...)`；核心库不包含 AOP 代理 |
| `Messages` / `MessageKey` / `Text` / `Arg` | `com.ultikits.zero.*` 下的同名类型；`Text.of(key, args...)` 会延迟携带参数 |
| `Messages.forEachRecipient` / `sendActionBar` | 方法保留 |
| `Messages#isDefined(MessageKey, Locale)` | `messages.has(key)` / `has(path)`，检查任意已加载语言 |
| `NotificationService#sendTitleNotification` / `sendSubTitleNotification` | `messages.sendTitle(audience, title, subtitle, fadeIn, stay, fadeOut, args...)`，两个 `Text` 和三个 `Duration` |
| `NotificationService#sendBossBarNotification` | 核心库不提供；直接使用 `Audience#showBossBar` |
| `LocaleResolver` | `api.text.LocaleResolver`，通过 `ZeroBuilder.localeResolver` 安装 |
| `@Scheduled` | 注解保留；`periodKey` / `delayKey` 通过 `builder.scheduleTicks(key, zero -> ...)` 解析，provider 会收到正在运行的实例 |
| `Players.all()` / `Players.online()` | `zero.selection().onlinePlayers()`；`all()` 是不再单独提供的别名 |
| `Players.near(location, radius)` / `Players.withPermission(node)` | `selection.playersNear(location, radius)` / `selection.playersWithPermission(node)` |
| `Players.of(uuid)` / `Entities.of(uuid)` | `selection.player(uuid)` / `selection.entity(uuid)`；操作实时句柄前检查 `isPresent()` |
| `Entities.near(location, radius)` / `Entities.type(type)` / `Entities.inWorld(world)` | `selection.entitiesNear(location, radius)` / `selection.entitiesOfType(type)` / `selection.entitiesInWorld(world)` |
| `Chunks.inRadius(location, radius)` | `selection.loadedChunksNear(location, radius)`；只选择已加载区块 |
| `Selection` / `LiveSelection` / `SnapshotSelection` / `SingleSelection` / `Handle` / `ReadOnlyProperty` / `NumericProperty` | 同名类型位于 `com.ultikits.zero.api.runtime.selection` |
| `@EventListener` | `@Component` 加 `Listener` |
| `@CmdMapping(requireOp = true)` | `@Subcommand(value = "reload", requireOp = true)` |
| `@CmdSuggest` | `ZeroBuilder.suggestion(key, provider)` 加 `@Arg(suggest = "key")`；不再扫描建议注解 |
| AOP 事务 | 核心库不提供；使用显式 `transaction(...)` 或领域服务 |
| `EconomyUtils` / `TeleportService` / `EmailService` | 领域逻辑保留在插件中，参阅[示例集](../cookbook/index.md) |

注入 `SelectionService` 或调用 `zero.selection()`。在全局线程执行实时 Selection，避免 `ZERO-5005`。快照会冻结成员关系。将工作交给其他线程前先复制 UUID 等不可变值。快照中的 Bukkit 对象仍受线程归属约束。具体见[Selection](./selection.md)。

## 迁移问候命令

从 [HelloZero 项目](../getting-started/first-plugin.md)开始。保留插件描述文件、入口类和消息目录。将 `HelloCommand.java` 替换为下方示例，并在同一目录添加 `GreetingConfig.java`、`GreetingService.java` 和 `Greeting.java`。默认扫描会发现命令、配置和服务。首次调用 `zero.data(Greeting.class)` 时会打开实体表。

### `HelloCommand.java`

```java
package com.example.hellozero;

import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import org.bukkit.command.CommandSender;

@Command(name = "hello", description = "Greet someone")
public final class HelloCommand {
    private final GreetingService service;

    public HelloCommand(GreetingService service) {
        this.service = service;
    }

    @Subcommand("<name>")
    public void hello(CommandSender sender, @Arg("name") String name) {
        service.greet(sender, name);
    }
}
```

### `GreetingConfig.java`

```java
package com.example.hellozero;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;

@ConfigFile("greetings.yml")
public final class GreetingConfig extends ConfigModel {
    @Entry(path = "history.enabled")
    private boolean history = false;

    public boolean history() {
        return history;
    }
}
```

### `GreetingService.java`

```java
package com.example.hellozero;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.kernel.runtime.Service;
import com.ultikits.zero.kernel.text.Arg;
import org.bukkit.command.CommandSender;

@Service
public final class GreetingService {
    private final Zero zero;
    private final GreetingConfig config;
    private final Messages messages;

    public GreetingService(Zero zero, GreetingConfig config, Messages messages) {
        this.zero = zero;
        this.config = config;
        this.messages = messages;
    }

    public void greet(CommandSender sender, String name) {
        if (config.history()) {
            zero.data(Greeting.class).save(new Greeting(name));
        }
        messages.send(sender, "hello.greeting", Arg.string("name", name));
    }
}
```

### `Greeting.java`

```java
package com.example.hellozero;

import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

@Table("greetings")
public final class Greeting extends Entity<String> {
    @Column("name")
    private String name;

    public Greeting() {}

    public Greeting(String name) {
        this.name = name;
    }
}
```

### 验证迁移

构建插件并部署到测试服务端。从控制台运行 `hello Alex` 并检查回复。停止服务端，在 `plugins/HelloZero/greetings.yml` 将 `history.enabled` 设为 `true`，重启后再运行一次。正常关闭后检查 `plugins/HelloZero/data/greetings.json` 中是否包含 `Alex` 和自动生成的 ID。只使用测试名称。启用历史记录后，每次调用都会新增一行。

## 迁移已有数据

只更改 import 不会迁移 SQL 表或 UltiTools 数据目录。为每个实体单独规划导出和导入，并记录旧 ID 到 `String` 或 `Long` 的映射，包括其他表中的引用关系。必须保留已有 ID 时，在保存前显式设置。先导入到全新目录并演练，重启后比较行数、键、抽样查询和物品往返结果。

Repository 操作应留在全局线程。评估同步打开表的成本，以及 `flush()` 和 commit 等待写入的时间。JSON store 可在回调提交前抛错时回滚内存变更；提交期间的磁盘错误可能让不同文件处于不同版本。停止后续写入，保留受影响文件，并从已验证备份恢复后再重试。详见[数据指南](./data.md)和[容量限制](../advanced/compatibility.md#6-persistence-and-capacity-json-backend-v1)。

## 有意保留的差异

- 模块加载、UltiCloud、`/ul` 和 `/upm` 不属于 Zero。
- `@ConditionalOnConfig`、`@Bean` / `@Configuration`、`@ContextEntry`、`@AsyncCommand(timeout)` / `@RunAsync`、`@ExceptionCatch`、类级 `@CmdTarget` 和 AOP 事务不在 `0.9.0` 核心库中。目标类型由方法参数表达。核心支持 `@UsageLimit`、按配置绑定的 `@Cooldown(key=...)` 和 `@Scheduled(periodKey=...)`。详见[非目标范围](../advanced/compatibility.md#9-non-goals)。
- `ConfigChangeListener` 没有 listener registry，请覆盖 `ConfigModel.onReload()`。重载钩子在新快照安装后运行。
- 数据写入在 `flush()` 或 `close()` 前不会持久化。`save()` 会先修改内存；`zero.dataStore().transaction(tx -> ...)` 会在回调返回时提交并 flush。回调内首次通过 `zero.data(...)` 打开的表也会加入事务。
- `@Entry` 字段支持受支持标量类型的 `List<T>` / `Set<T>`，字段错误会聚合报告。
- `Entity<String>` 使用 UUID，`Entity<Long>` 为每张表分配 1、2、3… 的编号。
- 相等条件可以使用延迟索引。`key = true` 列还会强制唯一。
