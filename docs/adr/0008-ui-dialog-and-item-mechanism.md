# ADR-0008: Paper dialogs are the UI mechanism; item rendering stays in game

> English summary: `Notice`, `Confirm` and `Form` use Paper's dialog API; `ItemStack`/`ItemMeta`
> rendering remains in `game.item` as a controlled exception to ADR-0003.

- 状态：accepted
- 日期：2026-12-08
- 决策者：ui owner / item owner / architecture owner
- 关联：ADR-0003；`docs/ultikits-zero-design.md` §5.7、§5.9；`ARCH-Z05`、`ARCH-Z09`、`ARCH-Z21`

## 背景

`0.1.0` implemented notices and forms through chat and confirmations through a chest menu, while the
capability matrix promised Paper dialogs. It also kept `ItemMeta` rendering in `game.item`, which
ADR-0003 reserved for `platform.*.internal`.

## 决策

1. `Notice`, `Confirm` and `Form` are rendered with Paper's `Dialog` API through
   `Audience#showDialog`; `Menu` remains a chest inventory.
2. Dialog construction is split into a backend-neutral `UiDialog` and a Paper converter. The
   presenter seam lets tests assert the shape without a live server.
3. `ItemSpec`, `Items` and `ItemMarker` stay in `game.item`. `ItemStack`/`ItemMeta` are value
   transforms, not server registration; the layer rule remains "no `Bukkit.*` static call outside
   platform/bootstrap".
4. Item data components are limited to an explicit allowlist; unknown components are rejected. The
   JSON snapshot is additive and forward-compatible.
5. `ItemRenderer` is a real extension point: the UI backend consumes it and supports a viewer-aware
   overload; the default renderer resolves catalog keys through `Messages`.

## 后果

- 正面：the matrix promise is real, and the UI behavior is testable without a Minecraft client.
- 正面：the ADR-0003 exception is narrow and documented instead of silently violated.
- 负面：`game.item` still needs Paper at runtime; the kernel remains Paper-free.
- 负面：real dialog/chest interaction still needs a manual or client-driven UAT step.

## 替代方案

- Move all item rendering to `platform.paper.item`: rejected because it would remove the public
  `Items`/`ItemMarker` surface users already have and add a second facade for little benefit.
- Keep chat forms: rejected because it contradicts the capability matrix and removes input widgets.

## 复核日期

2027-06-30（与 Paper Dialog/数据组件 API 升级同步）
