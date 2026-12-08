# ADR-0006: The composition root may import lower-layer internals

> English summary: `bootstrap` is the only slice allowed to import another slice's `.internal`
> packages; every other slice still goes through contract packages, and internal classes remain
> outside the API index.

- 状态：accepted
- 日期：2026-12-08
- 决策者：maintainer
- 关联：`docs/ultikits-zero-design.md` §3.6；`ARCH-Z03`

## 背景

设计文档把 `bootstrap` 定为唯一组合根，并要求它「决定用哪个适配器、按什么顺序装配、如何逆序关闭」。
它同时把 `bootstrap` 允许导入的 internal 限定为 `platform.*.internal`。

实现 M1 时出现一个直接冲突：容器、注册台账、生命周期编排与诊断都属于 `kernel.runtime.internal`，
它们必须由组合根构造；但 `Zero`/`ZeroBuilder` 位于根包（entry 切片），按切片规则不能导入
`kernel.runtime.internal`。可以选择的绕过方式只有三种：把机制暴露成新的公共桥接类型、把容器挪到
`platform`、或者反射。前两种会破坏「internal 不是 API」与 public 类型预算，第三种违反「不反射进实现」。

## 决策

1. `bootstrap` **可以**导入任意下层（kernel、game、platform）的 `.internal` 包；这是组合根的唯一特权。
2. 其他切片之间的 `.internal` 导入仍然是结构违规；`entry` 以外没有任何豁免。
3. `bootstrap.internal` 自身仍是 internal：只有根包的 `Zero`、`ZeroBuilder`、`ZeroPlugin` 是公共入口。
   internal 类可以为 `public`（组合根要 `new`），但不进入 API 索引、不受兼容承诺。
4. ArchUnit 的跨切片 internal 规则对 `bootstrap` 放行（`ArchitectureRules`），违规夹具继续证明
   其他切片仍会被拦截。
5. 任何新切片都不得以此为理由扩大豁免；组合根新增依赖仍须在 PR 中说明原因。

## 后果

- 正面：公共 API 保持精简；容器、扫描器和台账不会因为「bootstrap 要 new」而变成承诺面。
- 正面：组合根可以在一个地方完成全部装配与逆序关闭，符合 §3.3 的职责表。
- 负面：`bootstrap` 能看到下层实现细节，存在绕过契约直接调用的诱惑；评审需要盯住
  「组合根只装配、不放业务逻辑」。
- 负面：internal 类的构造器变更会同时影响组合根；这是 internal 的既有代价。
- 中性：设计文档中「只允许 platform internal」的表述被本 ADR 扩展；原句在其他方面仍然有效。

## 替代方案

- **公开桥接类型**：例如在 `kernel.runtime` 放一个 `KernelRuntime` 公共类。可行，但会增加公共类型、
  把机制写进 API 索引，并且与「internal 不是 API」的语义冲突。
- **把容器放进 `platform`**：会让容器依赖 Paper，破坏 kernel lane，也会把纯机制与适配器混在一起。
- **反射构造 internal**：违反「不反射进实现」，且失去编译期检查。

## 复核日期

2027-06-30（与季度架构评审同步；若组合根开始承载业务逻辑，立即收紧）。
