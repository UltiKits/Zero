# ADR-0004: One published artifact from four reactor modules

> English summary: the reactor has four modules to enforce layers at compile time, but consumers see
> exactly one coordinate — `com.ultikits:UltiKits-Zero` — a shaded JAR with a flattened POM that has no
> parent, no dependencies and no repositories.

- 状态：accepted
- 日期：2026-12-08
- 决策者：maintainer
- 关联：`docs/ultikits-zero-design.md` §3.4、§6.6；`ARCH-Z11`、`ARCH-Z13`

## 背景

层方向如果只靠 ArchUnit，违规仍然可以编译通过；拆成 Maven 模块后，`kernel` 的 classpath 上根本
没有 `paper-api`，越界会在 `mvn compile` 阶段失败。但模块拆分不能把成本转嫁给消费者：消费者不应
被要求声明四个坐标、对齐版本，或在缺少某个模块时调试 `NoClassDefFoundError`。

同时，Paper 的 `plugin.yml libraries` 会解析 POM 链，发布 POM 若保留未发布的 parent 或依赖，会导致
运行期多拉 JAR 或直接解析失败。

## 决策

1. reactor 固定四个模块：`ultikits-zero-kernel`、`ultikits-zero-game`、`ultikits-zero-platform`、
   `ultikits-zero-distribution`。
2. **只有 distribution 发布**，坐标为 `com.ultikits:UltiKits-Zero`；其余模块在父 POM 设
   `maven.deploy.skip=true`，不发布、不签名、不进入 Central。
3. distribution **shade** 前三个模块到一个 JAR；`paper-api`、Adventure、JetBrains annotations 均为
   `provided`，不得进入产物；过滤签名文件、`META-INF/maven/**` 与 `module-info.class`。
4. 发布 POM 由 `flatten-maven-plugin` 的 `ossrh` 模式生成：**无 `<parent>`、无 `<dependencies>`、
   无 `<repositories>`**，并保留 name、description、url、licenses、developers 与 scm。
5. JAR ≤ 1 MiB，且不含任何第三方类；`PublishArtifactIT` 在 `verify` 阶段断言 POM 与 JAR。
6. 发布物附 `-sources`；聚合 javadoc 在 0.1.0 发布门禁前完成，若聚合成本过高，允许按设计文档
   §3.4 的 fallback 只发布 sources，但不得省略 `-sources`。
7. 不发布别名坐标（`ultikits-zero`、`zero`、`UltiKitsZero`），避免 Paper 自动下载时出现版本分裂。

## 后果

- 正面：消费者只看到一个坐标、一个 JAR、零传递依赖；`libraries` 模式只解析一个 POM。
- 正面：层方向由模块图强制，不依赖扫描器；发布面小于 reactor 面。
- 负面：四个模块的构建配置、版本联动、重复 `META-INF` 处理与 javadoc 聚合需要持续维护。
- 负面：中间模块不能单独发布，高级用户无法只依赖 `kernel`；这是刻意的边界。
- 负面：shade 之后调试堆栈使用库的类名；重定位由消费者自行决定。

## 替代方案

- **单模块 + ArchUnit**：构建简单，但层违规仍可编译通过，边界会退化为建议。
- **发布全部四个模块**：消费者需要声明四个坐标并自行对齐版本，与「一条依赖」的目标冲突。
- **同时发布 shaded 与 thin JAR**：两个坐标会制造下载与缓存分裂，且 POM 语义不同，运维难以判断。

## 复核日期

2027-06-30（若构建时间或发布流程成本超过收益，按本项目 `R-03` 重新评估模块拆分）。
