# ADR-0003: Controlled platform types

> English summary: Paper is the only promised platform, so a small allowlist of Bukkit/Paper/Adventure
> types may appear in public signatures; mechanism types stay in `platform.*.internal`; adding a type
> requires an ADR and an API-index `platformTypes` entry.

- 状态：accepted
- 日期：2026-12-08
- 决策者：maintainer
- 关联：`docs/ultikits-zero-design.md` §3.7；`ARCH-Z09`

## 背景

「纯内核」不等于「整个库不出现 Bukkit 类型」。插件作者期望直接使用 `Player`、`ItemStack` 与
`Component`；为「未来可能换平台」给每个 Bukkit 类型造接口，成本高于收益，而 Paper 是唯一承诺的平台。
另一方面，把 `Inventory`、`ItemMeta`、`ConfigurationSection`、`Command`、`BukkitTask` 或 CraftBukkit/NMS
类型放进公开签名，会把平台机制细节变成兼容承诺，并让消费者依赖服务器实现。

因此治理目标不是「绝迹」，而是**受控**：一份可以评审的白名单，外加对「机制类型」的绝对禁令。

## 决策

1. `kernel` 不允许任何 Bukkit/Paper/Mojang 类型；Adventure 值类型按 ADR-0002 处理。
2. `game` **允许出现在公开签名**的受控类型只有：
   - `org.bukkit.entity.Player`
   - `org.bukkit.command.CommandSender`
   - `org.bukkit.inventory.ItemStack`
   - `org.bukkit.Location`、`org.bukkit.World`、`org.bukkit.entity.Entity`
   - `net.kyori.adventure.text.Component`
   - `net.kyori.adventure.audience.Audience`
   - `org.bukkit.Material`、`org.bukkit.NamespacedKey`、`org.bukkit.plugin.Plugin`（仅 `ItemMarker.forPlugin`）、`io.papermc.paper.datacomponent.DataComponentType`
3. `org.bukkit.plugin.Plugin`/`JavaPlugin` 只允许出现在 `entry`（`Zero`、`ZeroBuilder`、`ZeroPlugin`）。
4. 以下类型**永不**进入公开签名，只能留在 `platform.*.internal`：
   `Inventory`、`InventoryView`、`ItemMeta`、`ConfigurationSection`、`YamlConfiguration`、
   `Command`、`PluginCommand`、`BukkitTask`、`org.bukkit.craftbukkit.*`、`net.minecraft.*`。
5. **新增受控类型**必须：写 ADR、更新 `docs/architecture/rules.md`、在 API 索引的 `platformTypes`
   字段登记，并通过 maintained 的签名扫描。表中没有的类型不得进入 `game` 公开签名。
6. 「类型出现在签名中」与「调用 `Bukkit.*` 静态方法」是两种强度：前者受本清单约束，后者只允许
   在 `platform` 与 `bootstrap`（`ARCH-Z05`）。
7. 本清单是**封闭**的；通过反射读取 CraftBukkit 或 NMS 类型视为违反 `ARCH-Z09`。

## 后果

- 正面：消费者可以直接把熟悉的 Paper 类型与 Zero API 组合，不需要转换层或第二个依赖。
- 正面：兼容面被压缩到一张可审计的表；`Inventory`/`ItemMeta` 等机制变化不会成为库的破坏性变更。
- 负面：清单需要人工评审维护；API 索引与签名扫描在 M1 之前只能覆盖一部分。
- 负面：某些便利 API 需要额外包装（例如 UI 点击事件）以隐藏 `InventoryView`。
- 负面：如果未来支持第二个平台，受控类型会成为迁移障碍；这是明确接受的代价（非目标）。

## 替代方案

- **全量包装**：为每个 Bukkit 类型造接口，接口数超过实现数，测试替身膨胀（设计文档 `R-02`）。
- **完全禁止平台类型**：消费者必须在 Zero 与 Bukkit 之间来回转换，便利层失去意义。
- **允许任意平台类型**：机制细节成为兼容承诺，升级 Paper 会同时破坏消费者与库。

## 复核日期

2027-06-30（与 Paper 基线升级同步；新受控类型随时通过 ADR 追加）。
