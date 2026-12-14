---
title: "配置"
description: "使用 ConfigModel 绑定和校验 YAML，在重载时保留有效快照。"
---

在 `ConfigModel` 上声明一个 YAML 文件的路径、默认值和约束。binder 会先校验所有配置项，再更新字段或向文件中补充缺失键。本指南会添加商店数量限制、世界列表和自定义金额转换器。

## 1. 最小配置

```java
import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.Range;

@ConfigFile("config.yml")
public final class ShopConfig extends ConfigModel {

    @Entry(path = "shop.enabled", comment = "Enable the shop.")
    private boolean enabled = true;

    @Entry(path = "shop.max-items", comment = "Maximum items in one purchase.")
    @Range(min = 1, max = 64)
    private int maxItems = 16;
}
```

首次启动时会生成 `plugins/UltiShop/config.yml`：

```yaml
shop:
  # Enable the shop.
  enabled: true
  # Maximum items in one purchase.
  max-items: 16
```

初始化值用于新文件，注解声明路径、注释和约束。一个配置文件应只有一个所有者，并让 Zero 管理文件内容。

继承 `ConfigModel` 并标注 `@ConfigFile`。此类不要再标注 `@Component`。简单默认值可以使用普通具体类和无参构造器。

- 构造器注入时，将配置类放在 `ZeroPlugin` 默认扫描包下、添加扫描前缀，或在启用前注册 `builder.config(ShopConfig.class)`。
- 偶尔访问且不使用注入时，可以在全局线程调用 `zero.config(ShopConfig.class)`。第一次调用会绑定尚未声明的模型，并将其纳入之后的重载。后续调用返回同一模型。

## 2. 绑定过程

每次绑定时，Zero 会执行以下步骤：

1. 将 YAML 映射展开为带点号的路径。
2. 读取类层次结构中的所有 `@Entry` 字段。
3. 把每个已存在的值转换为字段类型并运行约束。
4. 按字段汇总转换与约束错误。
5. 校验成功后，为缺失键添加注释并安装值。
6. 注册重载与保存操作，并在首次绑定时调用 `onBound()`。

需要记住两点：

- **校验失败不会修改任何内容。** 字段保留旧值，异常为每条路径携带一项诊断。
- **缺失键使用当前字段值。** 新模型采用初始化器默认值。重载时字段可能已有管理员修改，因此删除键后重载可能把修改值写回。要重置配置，请明确写入期望值。

现有注释、未知键和键顺序都会保留。binder 只替换值并追加缺失项，不会把文件整体重写成 map。

## 3. 字段、路径与嵌套

`path` 是以点号分隔的 YAML 路径。为空时使用 Java 字段名：

```java
@Entry(path = "shop.limits.max-items")
private int maxItems = 16;
```

嵌套 YAML 和带点号的扁平键都支持：

```yaml
shop:
  limits:
    max-items: 16
```

```yaml
shop.limits.max-items: 16
```

同一文档中不能同时以两种形式声明同一路径，否则属于重复键。两个字段也不能绑定相同路径。路径片段仅允许字母、数字、`_` 和 `-`。

字段通常声明为 `private`，binder 会直接访问字段。使用可写实例字段，不要使用会导致绑定失败的静态字段。其他类需要读取字段时，为自己的代码添加 getter。

## 4. 支持的字段类型

| 类别 | 类型 | YAML 示例 |
| --- | --- | --- |
| 文本 | `String` | `A shop` |
| 布尔值 | `boolean`、`Boolean` | `true` |
| 数字 | `int`、`long`、`double`、`float` 及包装类型 | `64` |
| 枚举 | 任意 enum | `DIAMOND` |
| UUID | `UUID` | `6c1e…` |
| 时长 | `Duration` | `30s`、`5m`、`2h`、`3d`、`100ms` |
| Bukkit 类型 | `Material`、`NamespacedKey`、`World` | `DIAMOND`、`ultishop:shop`、`world` |
| 集合 | 上述标量类型的 `List<T>`、`Set<T>` | YAML 列表 |

`List` 和 `Set` 会对每个元素应用相同转换规则，并返回不可变副本。不支持 `Map` 字段；固定键应建模为字段。

`World` 会在绑定时查找。如果绑定时世界尚未加载，该字段会校验失败。如果配置必须早于世界加载，应绑定为字符串并稍后再解析世界。

## 5. 约束

| 注解 | 适用类型 | 含义 |
| --- | --- | --- |
| `@Range(min, max)` | 数字字段 | 包含上下界 |
| `@Size(min, max)` | `String`、`List`、`Set` | 长度或集合大小范围 |
| `@NotEmpty` | `String`、`List`、`Set` | 拒绝空值 |
| `@Pattern("regex")` | `String` | 全字符串匹配 |

约束在转换后执行。失败项会附带 `<file>:<path>` 和原因，并与其他失败一起报告：

```text
2 declaration error(s):
ZERO-2102 plugins/UltiShop/config.yml:shop.max-items: expected 1..64, got 128
ZERO-2102 plugins/UltiShop/config.yml:shop.name: must not be empty
```

复合值的校验应放在转换器中，并在安装前完成。`onBound()` 和 `onReload()` 都在字段安装后执行，因此钩子不能否决字段更新。

## 6. 列表与集合

```java
@Entry(path = "shop.blocked-worlds")
private List<String> blockedWorlds = List.of("creative");

@Entry(path = "shop.vip-permissions")
private Set<String> vipPermissions = Set.of("shop.vip");
```

```yaml
shop:
  blocked-worlds:
    - creative
  vip-permissions:
    - shop.vip
    - shop.staff
```

`Set` 可去重并保留 YAML 顺序。binder 返回不可修改的集合。不要原地修改，应整体替换值或维护自己的工作副本。

## 7. 使用 `ConfigConverter` 添加自定义类型

转换器负责把一个 YAML 标量映射为一个 Java 值。假设插件有提供 `parse`、`of` 和十进制 `toString()` 的 `Money` 类型。在 `configure` 或手动 builder 上注册转换器，且要在 `enable()` 前完成：

```java
builder.converter(Money.class, new ConfigConverter<Money>() {
    @Override
    public Money read(Object raw) {
        return Money.parse(String.valueOf(raw));
    }

    @Override
    public Object write(Money value) {
        return value.toString();
    }
});
```

```java
@Entry(path = "shop.starting-balance")
private Money startingBalance = Money.of(100);
```

```yaml
shop:
  starting-balance: "100.00"
```

转换器既适用于标量字段，也适用于 `List<Money>` 或 `Set<Money>` 的各个元素。`write` 返回字符串、布尔值、数字或这些类型的集合。`read` 遇到无效输入时抛出 `IllegalArgumentException`，返回 `null` 也会导致校验失败。

追加缺失键时也会使用转换器，因此自定义类型可从首次启动起往返读写。一个类型重复注册转换器会立即抛出 `IllegalArgumentException`。

## 8. 在组件中读取配置

绑定后的模型会注册为 bean，组件可按类型注入：

```java
@Component
public final class ShopService {
    private final ShopConfig config;

    public ShopService(ShopConfig config) {
        this.config = config;
    }
}
```

非组件代码可以调用 `zero.config(ShopConfig.class)`。优先使用注入，这样依赖关系清楚，配置缺失时也会在激活阶段失败。

## 9. 重载与保存

`ConfigModel` 提供三个操作：

| 操作 | 行为 |
| --- | --- |
| `reload()` | 重读文件并校验，成功后替换字段；失败时保留旧快照 |
| `save()` | 校验当前字段值，原位替换配置值并追加缺失键，保留注释和未知键 |
| `onReload()` | 成功重载后调用的钩子，可覆盖以失效基于配置派生的缓存 |

`zero.reload()` 会同时重载消息目录和所有已绑定配置，并返回 `ReloadReport`：

```java
ReloadReport report = zero.reload();
if (!report.successful()) {
    report.failures().forEach(failure -> sender.sendMessage(failure.format()));
}
```

报告统计成功重载的模型数和当前加载的消息条目数。`failures()` 包含配置和按 key 绑定的调度失败。消息目录警告需另查日志。校验失败会保留旧值。`onReload()` 抛错时，新值已经安装，Zero 会为该模型报告失败。

`onBound()` 在首次绑定时运行一次，适用于不依赖其他组件的派生值；需要重载后重建的缓存则放在 `onReload()`。

## 10. 多个配置文件

插件可以声明多个 `@ConfigFile`，它们分别绑定并一起重载：

```java
@ConfigFile("shop.yml")
public final class ShopConfig extends ConfigModel { ... }

@ConfigFile("messages.yml")
public final class MessageConfig extends ConfigModel { ... }
```

每个文件只负责一种关注点。单个庞大模型更难重载、审查，也更容易发生路径冲突。

## 11. 常见错误

| 现象 | 原因 | 修复 |
| --- | --- | --- |
| 启动时报 `ZERO-2102` | 值未通过约束或无法转换 | 根据诊断中的 `file:path` 定位 |
| `ZERO-2101` 重复键 | 同一路径同时使用嵌套和扁平形式，或绑定到两个字段 | 统一为一种声明 |
| 没有生成配置文件 | 类未扫描，或未标注 `@ConfigFile` | 检查包路径和注解 |
| 缺少必需配置依赖 | 注入前没有注册 | 调用 `builder.config(...)` 或扫描该类 |
| 删除的键以旧值重新出现 | 重载复用了当前模型值 | 显式写入期望值 |
| 重载没有变化 | 命令在错误的模型上调用了 `reload()`，或校验失败 | 检查 `ReloadReport` |
| 注释丢失 | 外部工具重写了文件 | binder 会保留自己写入的注释，外部重写不在保证范围内 |

## 12. 验证

1. 删除一个键并重启，检查它和注释是否使用默认值重新生成。
2. 设置无效值，确认激活失败、消息指出路径且没有字段被更改。
3. 运行重载命令，确认有效值无需重启即可变化，无效值则保留旧快照。
4. 修改列表并确认顺序保留。
5. 添加未知键并确认保存或重载后仍存在。
6. 将模型从扫描和显式声明中移除。依赖它的组件应激活失败；没有该依赖时，首次 `zero.config(...)` 应完成绑定。

单元测试可直接使用手工构造的模型调用服务，YAML 边界情况由 binder 自身测试覆盖。需要集成测试时，可在 MockBukkit 下使用临时数据目录加载插件并断言生成的 YAML。

## 13. 后续阅读

- [消息](./messages.md)：目录由同一 `zero.reload()` 重载。
- [数据](./data.md)：区分配置和运行时状态。
- [配置 API 参考](../../api-reference/configuration.mdx)：完整注解和方法。
