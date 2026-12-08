# UltiKits Zero：严格分层、零依赖的 Paper 插件库

> **English title:** UltiKits Zero — a strictly layered, zero-dependency Paper plugin library
>
> **English summary:** A standalone, embeddable library that keeps the daily-use conveniences of UltiTools
> (typed commands, config, messages, items, data, UI, scheduling) while removing its plugin host, module
> loader, cloud surface and third-party runtime dependencies. Its layers are compile-enforced, its slices are
> owned and gated, and a consumer may either shade one JAR or let Paper resolve it from Maven Central.
>
> **状态：** 设计提案 v0.1，2026-12-08。本文是 UltiKits Zero 的种子文档：同时定义产品边界、层与切片、
> 可执行规则、项目规范与验收路径。本文不表示任何代码已经存在。
> **基线：** Paper `26.3.build.258-stable` / Java 25；仓库事实快照为 `UltiTools-API 7.3.0-SNAPSHOT`
> （`feature/architecture-ports`）。文中每个数字都给复核命令，每条结构事实给仓库路径或 API 类名。
> **范围：** 新库 UltiKits Zero 的定位、接入方式、分层切片、规则门禁、特性范围、API 草案、项目规范、
> 里程碑与验收。
> **非目标：** 不在本仓库实现该库；不修改本仓库任何 tracked 文件；不把 UltiKits Zero 并入 UltiTools
> reactor；不承诺 Spigot、Folia 或跨 Paper 版本兼容。
> **复核方法：** 仓库事实给出路径与行号；Paper 事实给出 `paper-api` 类名或 Paper 文档；规模数字给出命令；
> 名称核查给出查询日期与接口。
> **语言：** 设计文档中文优先；代码、javadoc、提交信息英文优先；强度词统一为「必须 / 应当 / 可以」。

---

## 目录

- 0. 摘要
- 1. 定位、名称与边界
- 2. 三种接入方式与类加载模型
- 3. 目标模型：层 × 切片
- 4. 规则即代码
- 5. 特性范围与 API 草案
- 6. 项目规范与约束
- 7. 风险与反模式
- 8. 里程碑与验收
- 9. 开放问题
- 附录 A：证据索引
- 附录 B：从 UltiTools 迁移示例
- 附录 C：术语表
- 附录 D：名称备选与放弃理由

---

## 0. 摘要

UltiTools 已经不缺「减少样板代码」的能力：命令、配置、消息、物品、数据、UI、调度、事件，
每一块都有可用的注解或值对象。问题在于这些能力目前只能通过一个**服务端框架**获得：

- 它是 Paper 插件，不是库：外部插件必须写 `depend: [UltiTools]` 并调用 `UltiToolsAPI.connect(this)`；
- 它有自己的模块系统、模块 API 级别、分发与云连接，运行时由 Paper 解析 5 个第三方库；
- 主源码 `104,528` 行、kernel `10,782` 行，合计约 `115,310` 行、607 个源文件；`ARCHITECTURE-GOVERNANCE.md`
  记录的 public 类型声明为 `452` 个（快照见附录 A）。

UltiKits Zero 的答案是：**把「日常 20%」做成一个普通库**。它不是插件、不加载模块、不联网、不持有全局
状态；消费者只声明一个坐标，或者让 Paper 在启动前解析一个坐标。它提供一套受限但完整的声明面，
让一个小插件在命令、配置、消息、物品、数据与 UI 上少写样板代码，同时保留直接使用 Bukkit 的自由。

### 0.1 五个统一物

| 统一物 | 内容 |
| --- | --- |
| **四层** | `kernel`（纯契约与机制）、`game`（插件作者契约）、`platform`（唯一允许 Bukkit/Paper 机制的层）、`bootstrap`（组合根与入口）；依赖方向 `bootstrap → platform → game → kernel`，由 4 个 Maven 模块在编译期强制 |
| **八个切片** | `runtime`、`command`、`config`、`text`、`item`、`data`、`ui`、`entry`；每个切片有唯一 owner、契约包与 `.internal` 包 |
| **三条硬规则** | 层只能沿依赖方向；跨切片只能进契约包；平台类型只允许出现在受控清单内 |
| **两套门禁** | 结构门禁（ArchUnit + Maven Enforcer + 空基线）与 API 门禁（API 索引 + japicmp + 弃用台账） |
| **一个协议** | 公共类型的移动、重命名、拆分是兼容性事件：新类型 + 转发壳 + 迁移记录 + 至少一个 minor |

### 0.2 五条判断

1. **先治所有权，再治包名。** 包名只是结果；先让每个切片有 owner、契约和生命周期，再迁移目录，
   否则一次重命名会同时制造编译、兼容、文档与下游四类破坏。
2. **层用编译期强制，切片用门禁强制。** `kernel` 没有 `paper-api` 依赖，`game` 没有 `platform` 依赖，
   这些由 Maven 模块关系保证；切片方向、internal 泄漏、平台类型越界由 ArchUnit 保证。
3. **一个发布物，四个 reactor 模块。** 消费者只看到 `com.ultikits:UltiKits-Zero` 一个坐标、一个 shaded JAR、
   零传递依赖；模块拆分只服务于构建期边界，不增加接入成本。
4. **受控平台类型，不做全量包装。** `Player`、`ItemStack`、`Component` 就是产品的一部分；为「未来可能换平台」
   给每个 Bukkit 类型造接口，成本高于收益，而 Paper 是唯一承诺的平台。
5. **轻量是预算约束，不是省略治理。** 行数、public 类型、依赖、JAR 体积、启动时间都设上限；
   新增能力必须先证明它在预算内，而不是先写再砍。

### 0.3 规模预算

| 指标 | UltiTools 现状 | Zero 目标 | 复核方式 |
| --- | ---: | ---: | --- |
| 主源码行数 | 115,310 | 8,000–10,000 | 附录 A 的命令块 |
| public 类型声明 | 452 | 1.0 时 ≤ 60 | API 索引 |
| 声明式运行时依赖 | 5（Paper 解析） | **0** | POM + Enforcer |
| 发布物 | 1 个 shaded 插件 JAR | **1 个 shaded 库 JAR** | `mvn package` |
| 启动扫描预算 | 未公开 | 100 个组件 < 100 ms | 基准测试 |
| 接入成本 | `depend` + `connect()` | 1 条依赖或 1 行 YAML | 快速开始 |

### 0.4 与既有文档的关系

本文只回答「UltiKits Zero 是什么、放在哪、谁能依赖谁、如何防止退化」。它不重复：

- `DECLARATIVE-API.md` 对声明面生命周期的分析（本文复用其 `DISCOVER → VALIDATE → ACTIVATE → RUN → DISPOSE`
  词汇，并改成 `CLOSE` 以匹配库而不是模块宿主）；
- `CONVENIENCE-API.md` 对静态门面与注入服务的判定（本文复用「值模型 / 注入服务 / 静态门面」三层，
  并把它作为 API 规范，而不是逐项迁移）；
- `ARCHITECTURE-GOVERNANCE.md` 对五层十一刀片的治理（本文借用其「层 = 依赖方向、切片 = 变更所有权」
  的方法，但按库的形态缩减为四层八切片）。

---

## 1. 定位、名称与边界

### 1.1 为什么需要另一个库

一个只做小游戏的 Paper 插件，典型样板代码集中在五处：

| 场景 | 纯 Bukkit 的样板 | 作者真正想写的 |
| --- | --- | --- |
| 子命令 | `CommandExecutor` + `TabCompleter` + 参数解析 + 权限 + 别名 + usage | 「`/shop buy <item> [amount]` 调这个方法」 |
| 配置 | 读 YAML、默认值、类型转换、注释、校验、reload | 「这个字段叫什么、默认多少、范围多少」 |
| 消息 | 拼接、颜色、语言、占位符、缺失键回退 | 「这个 key 在这个玩家语言下长什么样」 |
| 数据 | JDBC/SQL/file、schema、ID、查询、并发、关服 flush | 「一张表 + 一个查询」 |
| 物品/UI | `ItemMeta`、PDC、监听器、点击判定、关闭清理 | 「一个带名字的按钮，点它做什么」 |

UltiTools 把这些都做成了注解或值对象，但它要求作者接受一个更大的整体：

- **宿主耦合**：插件必须依赖 UltiTools 插件存在，并在生命周期里 `connect`/`disconnect`；
- **框架面过宽**：模块系统、云连接、面板、管理命令、AOP 事务、指标、外部插件桥都在同一个 artifact 里；
- **运行时重量**：5 个第三方库、一个服务端插件、一个模块加载器。

UltiKits Zero 只取其中「日常 20%」：声明式命令、配置、消息、物品、数据、UI、调度、事件与诊断。
它不试图成为「更小的 UltiTools 服务端」，而是成为「插件自己的库」。

### 1.2 五个「零」

「Zero」不是营销修辞，而是五条可检查的承诺。

| 承诺 | 含义 | 机制 | 检查 |
| --- | --- | --- | --- |
| **零声明运行时依赖** | 发布 POM 不声明任何第三方运行时依赖；只使用 Paper 已提供的 Adventure、Gson、SnakeYAML | 发布 POM 无 `<dependencies>`；构建模块的 `paper-api` 为 `provided` | `mvn dependency:tree`、Enforcer |
| **零全局状态** | 没有 `Zero.getInstance()`、没有静态注册表；每个插件持有自己的 `Zero` 实例 | 依赖注入 + 实例级容器；静态只允许常量与纯函数 | ArchUnit、双实例测试 |
| **零配套插件** | 不是 Bukkit 插件，没有 `plugin.yml`，不要求 UltiTools、Vault、PlaceholderAPI 存在 | 普通 JAR；入口由消费者的 `onEnable` 调用 | 打包检查、示例插件 |
| **零运行期下载** | 库自身从不下载任何东西；自动下载只发生在启用前，由 Paper 的 library loader 完成 | 所有依赖在构建期或 Paper 启动期解析 | 源码扫描、离线测试 |
| **零静默失败** | 声明错误在启用前聚合报告；运行时错误有错误码、发送者回执与关联日志 | `DISCOVER → VALIDATE` 失败即拒绝；`ZeroException` + `ZERO-*` 码 | 诊断测试、错误码目录 |

这五条互相约束：为了零全局状态，不能靠静态注册表；为了零配套插件，不能假设服务端已有宿主；为了零静默失败，
不能在扫描阶段吞掉注解错误。后文的规则大多是这五条的直接推论。

### 1.3 名称与坐标

| 项 | 值 |
| --- | --- |
| 展示名 | **UltiKits Zero** |
| Maven 坐标 | `com.ultikits:UltiKits-Zero` |
| Java 包根 | `com.ultikits.zero` |
| 源码仓库 | 建议新建 `UltiKits/UltiKits-Zero`；不并入本 reactor |
| 许可证 | MIT（与 UltiTools 一致） |
| 首个版本 | `0.1.0`（experimental），1.0 前冻结公共名称 |

坐标大小写是刻意的：`UltiKits-Zero` 与家族现有 `UltiTools-API` 一致，消费者在 `plugin.yml` 的 `libraries`
中必须逐字复制。**不要**发布 `ultikits-zero`、`zero`、`UltiKitsZero` 等别名坐标；多坐标会让「Paper 自动下载」
出现版本分裂。

备选名与放弃理由见附录 D。名称已在 1.0 前定稿，包名变更属于破坏性变更。

### 1.4 三类读者

| 读者 | 他们已有 | 他们想要 | Zero 给什么 |
| --- | --- | --- | --- |
| 存量 Paper 插件作者 | 一个 `JavaPlugin`、一些命令、一个 `config.yml` | 少写命令/配置样板，不想引入服务端框架 | 一个 `Zero` 实例，按包扫描，按需注入 |
| UltiTools 模块作者 | 熟悉 `@CmdExecutor`、`@Table`、`Messages` | 一个不需要 `UltiTools` 宿主的轻量路径 | 同类词汇、更小的面、明确的迁移表 |
| 小型插件/团队 | 一两个插件、无专职架构 | 可预测、可测试、关服干净 | 强约束与自动门禁，避免「长成第二个框架」 |

服务器运维不是读者：Zero 不会作为插件出现在 `plugins/`。它要么在插件 JAR 内，要么由 Paper 在启用前缓存到
服务端 `libraries/`。

### 1.5 与其他项目的关系

| 项目 | 关系 |
| --- | --- |
| **UltiTools** | 同一设计词汇，零代码依赖、零插件依赖；可同服共存（包名、class 身份、静态状态都不同）。Zero 不是 UltiTools 的模块，也不读取 UltiTools 的配置或数据。 |
| **Bukkit / Paper** | Zero 不是平台抽象层，而是便利层。直接使用 `Player#sendMessage`、`Bukkit.getOnlinePlayers()` 永远是合法路径；只有「比直接调用多做一件有价值的事」的 API 才允许存在。 |
| **Cloud / CommandAPI** | 它们解决命令一棵树；Zero 还覆盖配置、消息、数据、UI，并且把命令与生命周期、诊断、权限绑定在一起。 |
| **Configurate** | 它解决配置树；Zero 的配置是「声明字段 + 注释 + 校验 + reload」，YAML 实现藏在 `platform`。 |
| **CocoaBeans 等工具库** | 它们是工具集合；Zero 是带生命周期与所有权的框架，规则与门禁是其产品的一部分。 |
| **Vault / PlaceholderAPI** | 不在核心；如果未来提供适配，放在 `platform` 的 `integrations` 切片，以可选依赖存在。 |

### 1.6 成功标准

1. **样板代码减半。** 一个约 300 行的纯 Bukkit 小插件，在命令、配置、消息、物品、数据五处迁移到 Zero 后，
   相关代码行数下降 ≥ 40%，且行为不变。
2. **两种接入方式可用。** 同一示例插件分别以 shaded 与 `plugin.yml libraries` 在 Paper 26.3 上启动，
   命令、配置、消息、数据、UI 全部通过冒烟测试。
3. **零依赖、单 JAR。** 发布 POM 没有运行时依赖；`mvn dependency:tree` 只看到 `paper-api`（provided）与测试依赖；
   发布 JAR ≤ 1 MB。
4. **声明错误零漏报。** 测试语料库中的每个错误声明（重复路由、未知参数类型、非 public 方法、无效配置键、
   非 `Listener` 的事件类）都在启用阶段被拒绝，并给出可定位的错误码。
5. **多副本安全。** 两个插件分别使用不同 Zero 版本（不同 classloader）时互不影响；同一插件的两个 `Zero`
   实例不共享可变状态。
6. **规则可执行。** 四层方向、切片方向、internal 泄漏、平台类型越界、静态状态、依赖禁令全部由 CI 检查；
   新项目基线为空，任何违规直接失败。

### 1.7 非目标

以下能力**不属于** UltiKits Zero，且不因「UltiTools 有」而自动纳入：

- 模块系统：从外部 JAR 加载模块、模块 API 级别、模块目录、模块间事件总线；
- UltiCloud、面板、WebSocket、远程请求、凭证与日志流；
- ByteBuddy AOP、`@Transactional` 代理事务、类重写；
- 外部插件桥（`UltiToolsAPI.connect` 的等价物）与跨插件服务发现；
- 经济、传送、邮件、通知、玩家缓存等领域服务（recipe 或 v1.1 可选适配，不进核心）；
- 响应式声明式 GUI（`abstracts.gui.declarative`）、拖拽/转移策略、槽位守恒；
- Folia 区域调度、Spigot 兼容、跨 Paper 版本兼容；
- 指标（bStats）、管理命令（`/ul`）、文档打包 Maven 插件；
- 测试套件（Testkit）在 1.0 内（v1.1 评估）；
- 「零配置魔法」：所有注册都必须是显式的，扫描是显式的包前缀。

---

## 2. 三种接入方式与类加载模型

### 2.1 总览

| 方式 | 消费者改动 | 构建期网络 | 首次启动网络 | 可重定位 | 适用 |
| --- | --- | :---: | :---: | :---: | --- |
| Shade | 一条 `compile` 依赖 + shade 配置 | 需要 | 不需要 | 可以 | 离线服务器、单 JAR 分发、想锁定版本 |
| `plugin.yml` `libraries` | 一行 YAML | 不需要 | 需要 | 不可以 | 小 JAR、希望由服务端缓存与统一升级 |
| `paper-plugin.yml` loader | 一个约 12 行的 loader 类 | 需要 | 需要 | 不可以 | 已经使用 Paper 插件描述符 |

三者互斥：**同一个插件必须只选一种**。混用会让同一份类出现在插件 JAR 与 library loader 两处，
插件 JAR 胜出，library loader 白下载；这不会立刻报错，但会让版本判断与调试变得不可预测。

### 2.2 方式一：Shade 进插件

消费者只声明一条普通依赖，由 `maven-shade-plugin` 打进自己的 JAR：

```xml
<dependency>
  <groupId>com.ultikits</groupId>
  <artifactId>UltiKits-Zero</artifactId>
  <version>0.1.0</version>
</dependency>
```

推荐同时重定位到消费者自己的命名空间：

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-shade-plugin</artifactId>
  <executions>
    <execution>
      <phase>package</phase>
      <goals><goal>shade</goal></goals>
      <configuration>
        <createDependencyReducedPom>false</createDependencyReducedPom>
        <relocations>
          <relocation>
            <pattern>com.ultikits.zero</pattern>
            <shadedPattern>com.example.myplugin.libs.zero</shadedPattern>
          </relocation>
        </relocations>
      </configuration>
    </execution>
  </executions>
</plugin>
```

要点：

- **只需要重定位 `com.ultikits.zero`。** Zero 不 shade 任何第三方库；Adventure、Gson、SnakeYAML 由 Paper 提供，
  重定位它们会与服务器类冲突。
- **重定位是推荐的，不是必须的。** 每个 Paper 插件有独立 classloader，即使两个插件各自 shade 同名包也不会互相覆盖；
  重定位的价值在于 `join-classpath`、反射、日志与堆栈可读性，以及避免其他库的类扫描器把两份同名类当成一份。
- **shade 后库的增量约 400–700 KB**（预算见 §0.3）；不含 natives、不含数据库驱动、不含日志实现。
- **离线可用。** 服务器不需要网络，也不需要 `libraries/` 缓存；升级由插件作者发版控制。
- **不要同时声明 `libraries`。** 见 §2.6。
- 消费者仍需自己声明 `paper-api`（`provided`），Zero 的 POM 不会传递它。

### 2.3 方式二：由 Paper 自动下载（`plugin.yml`）

```yaml
name: MyPlugin
main: com.example.myplugin.MyPlugin
version: '1.0.0'
api-version: '26.3'
libraries:
  - com.ultikits:UltiKits-Zero:0.1.0
```

Paper 的处理顺序：

1. 读取 `plugin.yml` 的 `libraries`，每一项必须是 `groupId:artifactId:version` 形式的 GAV；
2. 通过 Maven 解析器从配置的 Maven Central 镜像下载（默认镜像由 `PAPER_DEFAULT_CENTRAL_REPOSITORY`
   环境变量或 `org.bukkit.plugin.java.LibraryLoader.centralURL` 系统属性控制）；
3. 解析传递依赖，把结果缓存在服务端工作目录的 `libraries/` 下；
4. 为这个插件创建一个独立的 library `URLClassLoader`，把解析到的 JAR 加进去；
5. 插件 classloader 在自己的 JAR 与服务端类之后回退到 library loader（详见 §2.5）。

对 Zero 的具体影响：

- **只需要一行。** 发布 POM 没有依赖，所以 Paper 只解析一个 JAR，不存在传递依赖版本冲突。
- **首次启动需要网络。** 之后从 `libraries/` 缓存读取；离线服务器、受限网络或镜像不可用时，插件会在加载阶段失败。
- **不能重定位。** 类名就是 `com.ultikits.zero.*`；如果另一个插件也以 `libraries` 方式声明了不同版本，
  两者各自拥有独立 library loader，互不覆盖，但日志里会出现两份同名类，排查时要知道这一点。
- **只支持 Paper。** Spigot 不实现该加载机制；`libraries` 字段即使被解析也不会生效，
  结果是插件主类 `NoClassDefFoundError`；Zero 不承诺 Spigot。
- **只使用正式版本。** `libraries` 里不要写 `-SNAPSHOT` 或版本范围；Paper 的解析器会按 Maven 规则处理，
  但运维缓存与回滚会变得不可预测。
- **失败是加载失败，不是运行时异常。** 下载失败时插件不会启用，控制台给的是解析错误；运维需要恢复网络、
  修正镜像、预热缓存，或改用 shade 版本。

Paper 文档把 `libraries` 作为 `plugin.yml` 的正式字段；Bukkit 的 `PluginDescriptionFile#getLibraries`
javadoc 仍称其为 “preview feature”。Zero 把它当作**支持的接入方式**，但在发布说明中标注其运行期依赖
Paper 的实现细节（附录 A 给出证据）。

### 2.4 方式三：`paper-plugin.yml` + `PluginLoader`

`paper-plugin.yml` **没有** `libraries` 字段。它用 `loader` 指定一个 `PluginLoader`，由该 loader 在插件启用前
构建 classpath。消费者需要在自己的 JAR 里放一个约 12 行的类：

```java
package com.example.myplugin;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;

public final class ZeroLibraryLoader implements PluginLoader {
    @Override
    public void classloader(PluginClasspathBuilder builder) {
        MavenLibraryResolver resolver = new MavenLibraryResolver();
        resolver.addRepository(new RemoteRepository.Builder(
                "central", "default", MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR).build());
        resolver.addDependency(new Dependency(
                new DefaultArtifact("com.ultikits:UltiKits-Zero:0.1.0"), null));
        builder.addLibrary(resolver);
    }
}
```

```yaml
name: MyPlugin
version: '1.0.0'
main: com.example.myplugin.MyPlugin
api-version: '26.3'
loader: com.example.myplugin.ZeroLibraryLoader
```

注意事项：

- **loader 类必须在插件 JAR 内。** 这是鸡生蛋问题：loader 在 Zero 下载之前就要被加载，所以它只能依赖 JDK 与
  `paper-api`，不能 `import com.ultikits.zero.*`。
- **使用 Paper 的默认镜像，不要直连 Maven Central。** 直连会触发 Paper 的警告，也可能命中 Maven Central 的
  速率限制；`MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR` 是官方推荐值。
- **`loader` 与 `plugin.yml` 的 `libraries` 不要并用。** 如果两者同时存在，Paper 会同时贡献 classpath；
  用 `paper-skip-libraries: true` 明确关掉其中一个。
- **不想写 loader，就 shade。** 这是 `paper-plugin.yml` 用户最省事的路径。

### 2.5 类加载模型

```text
JVM
└─ Paper / 服务端 classloader            paper-api、Adventure、Gson、SnakeYAML、服务端实现
   └─ 插件 classloader (MyPlugin.jar)    第 1 层：插件自己的类
      ├─ 父委托 → 服务端 classloader
      ├─ 插件 JAR
      └─ library loader (UltiKits-Zero)   第 2 层：该插件声明的库
         └─ 父委托 → 服务端 classloader
```

`PluginClassLoader` 的查找顺序（Paper 26.3 源码中的 `loadClass0`）是：

1. `super.loadClass`：先父委托，再插件自己的 JAR；
2. 如果没找到，且允许查库，则查该插件的 `libraryLoader`；
3. 如果仍没找到，再查 `classLoaderGroup`（只对显式 `join-classpath` 的依赖可见）；
4. 否则 `ClassNotFoundException`。

由此得到四条对库有约束力的事实：

1. **服务端提供的类优先。** Adventure、Gson、SnakeYAML、`paper-api` 来自服务端，Zero 不得 shade 它们；
   否则会出现「同名类两个 class 身份」的 `ClassCastException`。
2. **插件 JAR 优先于 library loader。** 同一插件同时 shade 与 `libraries` 时，shade 的副本生效；
   这不是错误恢复机制，而是必须避免的配置。
3. **library loader 是每插件独立的。** 两个插件声明同一个 GAV，也各自加载一份类；静态字段不共享，
   这既是隔离，也是「不能用静态注册表」的原因。
4. **`join-classpath` 会暴露其他插件的库。** 另一个插件可以看到你的 Zero 类；因此公开 API 的稳定性与
   「无静态可变状态」不只是卫生问题，而是跨插件契约。

### 2.6 混用、重复副本与版本冲突

| 场景 | 结果 | 建议 |
| --- | --- | --- |
| 同一插件 shade + `libraries` 同版本 | 插件 JAR 胜出；library loader 仍下载一份；类身份以 JAR 为准 | 只选一种；CI 检查 `plugin.yml` 是否含 `libraries` 且 POM 是否 shade |
| 同一插件 shade + `libraries` 不同版本 | JAR 版本生效；`plugin.yml` 的版本是谎言 | 禁止；发布检查 |
| 两个插件各自 shade，不同版本 | 各自 classloader 隔离；互不影响 | 允许；重定位可改善日志 |
| 两个插件各自 `libraries`，不同版本 | 各自 library loader 隔离；互不影响 | 允许；但服务端 `libraries/` 缓存会保留两份 JAR，属正常 |
| 插件 A `join-classpath` 到插件 B，B 含 Zero | A 能看到 B 的 Zero 类；如果 A 也 shade，可能二义 | 公开插件不要依赖其他插件的库；把 Zero 视为私有 |
| 通过 `/reload` 重载插件 | 命令注册无法安全撤销；Zero 会把命令置为 inert 并记录警告 | 修改命令集后重启服务器；不要依赖 `/reload` |

### 2.7 对比

| 维度 | Shade | `plugin.yml libraries` | `paper-plugin.yml loader` |
| --- | --- | --- | --- |
| 消费者改动 | POM + shade 配置 | 一行 YAML | 一个 loader 类 + 一行描述符 |
| 首次启动网络 | 不需要 | 需要 | 需要 |
| 服务器离线 | 可用 | 不可用（除非缓存已预热） | 不可用（除非缓存已预热） |
| JAR 体积 | +400–700 KB | 约 0 | 约 0 |
| 版本升级 | 重新发插件 | 改 YAML 版本，重启 | 改 loader 里的版本，重启 |
| 重定位 | 可以 | 不可以 | 不可以 |
| 中央仓库依赖 | 构建期 | 运行期 | 运行期 |
| 失败模式 | 构建失败 / 运行时类缺失 | 插件加载失败 | 插件加载失败 |
| 适合 | 公开插件、离线服、锁定版本 | 内部插件、想减小 JAR | 已用 Paper 描述符 |

### 2.8 这些事实反向约束库的设计

| 约束 | 原因 | 对应规则 |
| --- | --- | --- |
| 无静态可变注册表 | 每插件一份类，静态状态不共享；共享会制造隐蔽的跨插件行为 | `ARCH-Z06` |
| 无 `ServiceLoader` | `META-INF/services` 在多副本、重定位、shade 合并下都不可靠 | `ARCH-Z10` |
| 无包名字符串字面量 | 重定位只改字节码引用，不改字符串；字符串会导致扫描/反射失效 | `ARCH-Z10` |
| 资源用绝对路径常量 | shade 不重命名资源；相对路径在重定位后指向错误位置 | `ARCH-Z10` |
| 不假设自己是唯一副本 | 两个版本可能同时存在；不得用进程级单例协调 | `ARCH-Z06` |
| 不使用 agent / instrumentation | 库没有启动参数控制权；改字节码会与 Paper 的更新冲突 | 评审 + `ARCH-Z11` |
| 不在运行期下载 | 库没有网络生命周期；下载应由构建期或 Paper 启动期完成 | `ARCH-Z16` |
| 不反射进 CraftBukkit/NMS | 版本耦合、封禁风险、无法测试 | `ARCH-Z09` |

---

## 3. 目标模型：层 × 切片

### 3.1 两个正交轴

只按层组织，会得到 `utils`/`manager` 式的「层名正确、职责无限膨胀」；只按切片组织，会得到一堆互相导入的
`command`、`ui`、`data`，环从包级升到切片级。因此同时定义两个轴：

- **层（layer）** 回答「谁能依赖谁、什么能做、什么绝对不能做」。层是依赖方向与可见性。
- **切片（slice）** 回答「这块代码谁拥有、改它要通知谁、契约和内部实现分别是什么」。切片是变更所有权。

一个类型同时属于某一层和某一切片。例如：

| 类型 | 层 | 切片 |
| --- | --- | --- |
| `Messages`（渲染契约） | `kernel` | `text` |
| `PaperTextRenderer` | `platform` | `text` |
| `UiService` | `game` | `ui` |
| `CommandTreeCompiler` | `kernel` | `command` |
| `PaperCommandInstaller` | `platform` | `command` |
| `Zero`（入口） | `bootstrap` | `entry` |

### 3.2 四层

```text
bootstrap   组合根、入口、装配顺序、关闭
   │  依赖
   ▼
platform    Paper 机制、适配器、JSON 存储
   │  依赖
   ▼
game        插件作者契约（受控 Bukkit 类型只出现在签名中）
   │  依赖
   ▼
kernel      纯契约与机制（禁止 org.bukkit / io.papermc / com.mojang）
```

箭头表示「上层依赖下层」。`bootstrap` 是唯一组合根；`platform` 依赖 `game`，不是反过来；`game` 依赖 `kernel`。

**依赖矩阵**（行 = 调用方，列 = 被依赖方）：

| 从 \ 到 | kernel | game | platform | bootstrap |
| --- | :---: | :---: | :---: | :---: |
| `kernel` | ✓ | ✗ | ✗ | ✗ |
| `game` | ✓ | ✓ | ✗ | ✗ |
| `platform` | ✓ | ✓ | ✓ | ✗ |
| `bootstrap` | ✓ | ✓ | ✓ | ✓ |

**为什么是四层，而不是照搬父项目的五层：**

1. **不设 `api` 叶层。** 父项目的 `api` 是给外部插件连接用的静态门面（`UltiToolsAPI`）。Zero 没有外部连接，
   消费者直接构造 `Zero` 实例；对外 API 由 `kernel`/`game` 的契约包加 API 索引约束，不需要一层只做转发的门面。
   少一层，就少一个会变成「第二个 utils」的落点。
2. **不设 `distribution` 运维层。** 库没有模块分发、云、面板、管理命令；`bootstrap` 已经承担唯一组合根。
   消费者如何打包（shade 或 `libraries`）属于构建/分发决定，不是运行时层。
3. **`platform` 内含 `platform.data`。** 存储后端不依赖 Paper 机制，但依赖服务器提供的序列化库与文件系统；
   它仍然属于适配层。规则：`platform.data` **不得**导入 `org.bukkit` / `io.papermc`，由 ArchUnit 检查。

**硬规则（编译期 + 门禁双重）：**

- `kernel` 不得导入 `org.bukkit`、`io.papermc`、`com.mojang`、`net.minecraft`；
- `game` 不得导入 `platform.*`；
- `platform` 不得导入 `bootstrap.*`；
- 任何层不得导入其他层的 `.internal` 包，唯一例外是 `bootstrap` 可以导入 `platform.*.internal`；
- `platform.data` 不得导入 Bukkit/Paper；
- `bootstrap` 之外不得出现 `Bukkit.*` 静态调用。

### 3.3 各层职责

| 层 | 一句话职责 | 必须 | 禁止 | 可测试性 |
| --- | --- | --- | --- | --- |
| `kernel` | 与平台无关的契约与机制 | 纯 Java + Adventure 值词汇（`Component`、`Key`）；生命周期、容器、诊断、命令/配置/文本/数据模型；纯函数与不可变值 | 导入 Bukkit/Paper/Mojang；`Bukkit.*`；直接读写服务器文件；网络；反射进服务端实现 | 纯 JUnit，不需要 Paper，不需要 MockBukkit |
| `game` | 面向插件作者的契约 | 依赖 `kernel`；在签名中使用受控平台类型（§3.7）；用值对象表达输入输出 | 调用 `Bukkit.*`；注册监听器/命令；打开 inventory/dialog；解析 YAML/JSON；持有平台 task id | 契约测试 + MockBukkit 适配器测试 |
| `platform` | 唯一允许 Bukkit/Paper 机制的层 | 实现 `kernel`/`game` 声明的端口；线程映射；命令/配置/文本/物品/UI/数据的 Paper 或文件系统适配 | 被 `kernel`/`game`/根入口依赖；持有跨宿主静态状态；把平台异常原样抛给作者 | MockBukkit 契约测试 + 真实 Paper IT |
| `bootstrap` | 组合根与入口 | 依赖全部下层；决定「用哪个适配器、按什么顺序装配、如何逆序关闭」；暴露 `Zero`、`ZeroBuilder`、`ZeroPlugin` | 业务逻辑；把装配细节泄漏进 `game`/`kernel` 的契约；静态单例 | 真实 Paper IT + 示例插件 |

**Adventure 的位置。** 父项目把 Adventure 视为「可移植词汇」而不是平台。Zero 沿用这一判断：`Component`、`Key`、
`TextColor` 可以在 `kernel` 使用；`Audience`、`Player`、`GlobalTranslator` 只能出现在 `game` 及以上。
`kernel` 的构建 POM 可以声明 `adventure-api` 为 `provided`，但发布 POM 不声明任何依赖。

### 3.4 模块拓扑：四个 reactor 模块，一个发布 JAR

| 模块 | 内容 | 依赖 | `paper-api` | 发布 |
| --- | --- | --- | :---: | :---: |
| `ultikits-zero-kernel` | `kernel.*` | 无内部依赖 | 不允许 | 否 |
| `ultikits-zero-game` | `game.*` | kernel | provided | 否 |
| `ultikits-zero-platform` | `platform.*` | game、kernel | provided | 否 |
| `ultikits-zero-distribution` | 根入口 + `bootstrap.*`，shade 前三模块 | 全部 | provided | **是**（`UltiKits-Zero`） |

**为什么拆模块：** 层方向如果只靠 ArchUnit，违规仍然可以编译通过；拆成 Maven 模块后，`kernel` 的 classpath 上
根本没有 `paper-api`，`game` 的 classpath 上没有 `platform`，越界会在 `mvn compile` 阶段失败。这是比「写完再扫」
更强的约束，也正是父项目只值得优先物理拆分 `kernel` 的原因。

**为什么消费者仍只看到一件东西：**

- 只有 `ultikits-zero-distribution` 发布，坐标为 `com.ultikits:UltiKits-Zero`；
- 它把 kernel/game/platform 的类 shade 进同一个 JAR，**发布 POM 不保留 `<dependencies>`**；
- 因此 Paper 的 `libraries` 只解析一个 JAR，shade 消费者也只多一个 JAR，不存在传递依赖、版本对齐或
  「少带了一个模块」的问题；
- 其余三个模块在父 POM 设 `maven.deploy.skip=true`，不发布、不签名、不进入 Central。

**发布 POM 必须自包含。** Paper 的 Maven 解析器会解析 POM 链；如果发布 POM 继承了一个未发布的 parent，
或保留了 shade 前的 `<dependencies>`，消费者会在运行期拉取额外 JAR 或直接解析失败。构建必须：

1. 用 `flatten-maven-plugin`（或等价的 `dependency-reduced-pom` 流程）生成扁平 POM；
2. 生成后的 POM 不含 `<parent>`（或 parent 已发布）、不含 `<dependencies>`；
3. CI 读取 `target/*.pom` 做断言：`dependency` 元素数量为 0。

**代价与收益：**

| 代价 | 收益 |
| --- | --- |
| 4 个模块的构建配置、版本联动、javadoc 聚合 | 层方向编译期强制，不依赖扫描器 |
| shade 自家模块，需要处理重复 `META-INF` 与资源 | 消费者只看到一个坐标、一个 JAR、零传递依赖 |
| 中间模块不能单独发布（默认） | 无法被下游误依赖；公共面只有发布 JAR |

**Javadoc 策略：** 发布 JAR 附 `-sources` 与 `-javadoc`；javadoc 由 distribution 模块聚合三个源码目录生成，
CI 验证公开包都有文档、没有断链。若聚合成本过高，允许在 1.0 前改为「只发布 sources，javadoc 由 docs 站点生成」，
但必须保持 `-sources`。

### 3.5 切片清单

切片是**所有权**单位，不是层。一个切片可以在多层有代码，但每层代码遵守该层规则；切片的契约包是其他切片
唯一允许导入的入口。

| 切片 | 所在层 | 契约包（跨切片可见） | internal 包 | 激活时注册 | 关闭时释放 | owner |
| --- | --- | --- | --- | --- | --- | --- |
| `runtime` | kernel / game / platform / bootstrap | `kernel.runtime`、`kernel.runtime.spi`、`game.runtime` | `kernel.runtime.internal`、`platform.paper.runtime.internal` | 容器、调度任务、事件监听、注册台账 | 逆序取消/注销、关闭容器 | runtime owner |
| `command` | kernel / game / platform | `kernel.command`、`kernel.command.annotation`、`game.command`、`game.command.spi` | `kernel.command.internal`、`platform.paper.command.internal` | 命令与别名、补全器、权限 | 移除 known commands、置为 inert | command owner |
| `config` | kernel / platform | `kernel.config`、`kernel.config.spi` | `kernel.config.internal`、`platform.paper.config.internal` | 绑定配置、写入缺失键 | flush、关闭文件句柄 | config owner |
| `text` | kernel / game / platform | `kernel.text`、`kernel.text.spi`、`game.text` | `kernel.text.internal`、`platform.paper.text.internal` | 装载 catalog、注册 locale 解析 | 卸载 catalog、清理缓存 | text owner |
| `item` | game / platform | `game.item`、`game.item.spi` | `platform.paper.item.internal` | 无状态（渲染/编解码） | 无 | item owner |
| `data` | kernel / platform | `kernel.data`、`kernel.data.spi` | `kernel.data.internal`、`platform.data.internal` | 打开存储、加载索引 | flush、关闭存储、释放锁 | data owner |
| `ui` | game / platform | `game.ui`、`game.ui.spi` | `platform.paper.ui.internal` | 无（会话按需创建） | 关闭会话、清理玩家退出回调 | ui owner |
| `entry` | bootstrap | `com.ultikits.zero`（根包） | `bootstrap.internal` | 装配全部切片 | 逆序关闭全部切片 | maintainer |

**切片数量判断：** 稳定在 8 个。再少会把 `command` 与 `ui` 合并成新的 `game` 大包；再多会让每个切片小到
无法独立评审。`runtime` 与 `entry` 是两个必要的大切片：前者是机制，后者是装配。

**七个端口，不再多。** 只有真正需要替换或需要测试替身的行为才抽象成端口：

| 端口 | 声明位置 | 实现 | 用途 |
| --- | --- | --- | --- |
| `RuntimeBackend` | `kernel.runtime.spi` | `platform.paper.runtime` | 调度、监听器注册、命令注销、日志 |
| `CommandInstaller` | `game.command.spi` | `platform.paper.command` | 把编译后的命令树装进服务器 |
| `ConfigCodec` | `kernel.config.spi` | `platform.paper.config` | YAML 读取、注释写入、原子保存 |
| `TextBackend` | `kernel.text.spi` | `platform.paper.text` | MiniMessage 渲染、catalog 装载、locale |
| `ItemRenderer` | `game.item.spi` | `platform.paper.item` | `ItemSpec` → `ItemStack`、PDC |
| `DataStore` | `kernel.data.spi` | `platform.data.json`（v1.1 增加 JDBC） | 行读写、索引、原子提交 |
| `UiBackend` | `game.ui.spi` | `platform.paper.ui` | 箱子菜单、Dialog、会话清理 |

**不抽象的行为**（直接放在 `platform`，不为它们造接口）：权限检查、玩家查询、物品栈复制、声音、粒子、
世界/位置、配置节点遍历、命令参数基础类型。把它们集中到 `platform`，而不是给每个 Bukkit 类包一层。

**切片之间的依赖：**

- `command` 可以依赖 `text`（错误消息）、`runtime`（调度/台账）、`config`（冷却与权限配置）；
- `ui` 可以依赖 `text`、`item`、`runtime`；
- `data` 可以依赖 `runtime`（异步写）、`config`（连接参数）；
- `entry` 可以依赖全部；
- 反向依赖（如 `text` 依赖 `command`）一律禁止；
- 切片之间不得形成环（同一切片内部的包环允许，但要在结构报告中列出）。

### 3.6 包命名与可见性

**命名模式：**

```text
com.ultikits.zero.<layer>.<slice>[.<sub>][.spi][.internal]
```

示例：

| 用途 | 包 |
| --- | --- |
| 内核生命周期契约 | `kernel.runtime` |
| 内核调度端口 | `kernel.runtime.spi` |
| 内核命令注解 | `kernel.command.annotation` |
| 内核命令模型 | `kernel.command` |
| 游戏面命令上下文 | `game.command` |
| 游戏面 UI 契约 | `game.ui` |
| Paper 命令适配 | `platform.paper.command` |
| Paper UI 适配 | `platform.paper.ui` |
| JSON 存储 | `platform.data.json` |
| 组合根内部 | `bootstrap.internal` |
| 入口契约（仅 `Zero`、`ZeroBuilder`、`ZeroPlugin`） | `com.ultikits.zero` |

**可见性规则：**

1. **契约包 = 切片根包 + `.spi` + 显式声明的子包（如 `.annotation`）。** 其他切片可以导入；
   每个契约包必须有 `package-info.java`，写明受众、生命周期、线程契约与 API 状态。
2. **`.internal` 子包 = 实现。** 只有同层或上层可以导入；跨切片导入 `.internal` 视为结构违规。
   `bootstrap` 是唯一允许导入 `platform.*.internal` 的消费者，因为它要实例化适配器。
3. **`.internal` 里的 `public` 类不是 API。** 它们可以 `public`（`bootstrap` 要 new），但不进入 API 索引，
   不受兼容承诺；是否 `public` 由「装配是否需要」决定，而不是由「有没有人想用」决定。
4. **禁止包名：** `utils`、`util`、`impl`、`common`、`shared`、`manager`、`abstracts`、`interfaces`、`helper`。
   纯函数放在使用它的切片内部；只有真正跨切片的通用类型才以具名类型放进 `kernel.runtime` 根包，
   不新建 `utils`/`util` 包，且必须满足「无平台、无状态、无 I/O」。
5. **根包只放三个入口类型。** `com.ultikits.zero` 下只允许 `Zero`、`ZeroBuilder`、`ZeroPlugin`；
   装配内部在 `bootstrap.internal`。这条规则防止根包变成「什么都能放」的默认位置。
6. **每个 public 类型都有 API 索引条目。** 没有索引条目的 public 类型视为违规；索引由源码注解生成，
   不允许手写维护两份。

### 3.7 受控平台类型清单

「纯内核」不等于「整个库不出现 Bukkit 类型」；Paper 是唯一承诺的平台，插件作者也期望用 `Player`、`ItemStack`。
治理目标是**受控**，不是绝迹。

| 类型 | kernel | game | platform | 允许出现在公开签名 | 理由 |
| --- | :---: | :---: | :---: | :---: | --- |
| `org.bukkit.entity.Player` | ✗ | ✓ | ✓ | ✓（game 起） | 玩家是一等概念；UI、命令、消息都需要 |
| `org.bukkit.command.CommandSender` | ✗ | ✓ | ✓ | ✓ | 命令发送者与消息受众 |
| `org.bukkit.inventory.ItemStack` | ✗ | ✓ | ✓ | ✓ | 真实物品必须与服务器交互 |
| `org.bukkit.Location` / `World` / `Entity` | ✗ | ✓ | ✓ | ✓ | 调度、传送、实体上下文需要线程亲和 |
| `net.kyori.adventure.text.Component` | ✓ | ✓ | ✓ | ✓ | 可移植文本词汇 |
| `net.kyori.adventure.audience.Audience` | ✗ | ✓ | ✓ | ✓ | 运行时受众，不属于值模型 |
| `org.bukkit.Material` / `NamespacedKey` / `DataComponentType` | ✗ | ✓ | ✓ | ✓ | 物品注册表是平台能力 |
| `org.bukkit.plugin.Plugin` / `JavaPlugin` | ✗ | ✗ | ✓ | ✓（仅 entry） | 生命周期宿主 |
| `Inventory` / `InventoryView` / `ItemMeta` | ✗ | ✗ | ✓ | ✗ | 机制细节，留在 `platform.*.internal` |
| `ConfigurationSection` / `YamlConfiguration` | ✗ | ✗ | ✓ | ✗ | YAML 实现细节 |
| `Command` / `PluginCommand` / `BukkitTask` | ✗ | ✗ | ✓ | ✗ | 平台注册与调度句柄 |
| `org.bukkit.craftbukkit.*` / `net.minecraft.*` | ✗ | ✗ | ✗ | ✗ | 版本内部实现，禁止 |

**规则：**

- `kernel` 一个平台类型都不允许；Adventure 的 `Component`/`Key` 视为可移植词汇。
- 新增受控类型必须走 ADR，并写入 API 索引的 `platformTypes` 字段；表中没有的类型不得进入 `game` 公开签名。
- **类型出现在签名中**与**调用 `Bukkit.*` 静态方法**是两种强度：前者受本表约束，后者只允许出现在
  `platform` 与 `bootstrap`（ArchUnit 检查）。
- 平台类型不得出现在 `.internal` 之外，除了本表列出的「允许签名」项。

### 3.8 生命周期与线程

#### 3.8.1 五阶段

| 阶段 | 谁负责 | 做什么 | 允许的效果 | 禁止 |
| --- | --- | --- | --- | --- |
| `DISCOVER` | `runtime`（扫描器）+ `entry` | 读插件 JAR 条目、按包前缀过滤、加载类元数据、构造不可变 spec | 只读类路径与注解；不初始化用户类 | 实例化组件、注册、写文件、发消息 |
| `VALIDATE` | `command` / `config` / `data` / `runtime` | 解析 Bean/键/类型引用；编译命令树；校验配置；聚合一错误 | 只读运行时元数据；可读文件做校验 | 注册、启动任务、开屏、调用用户回调 |
| `ACTIVATE` | `entry`（装配器） | 创建容器、实例化组件、绑定配置、打开存储、装载 catalog、注册命令/监听/任务 | 写；每个效果登记逆操作 | 执行用户业务逻辑；吞掉激活失败 |
| `RUN` | 各切片 | 命令、调度、UI、数据读写、消息 | 用户代码的效果，必须在方法体或返回值可见 | 在 `build()`/`validate()` 里做这些事 |
| `CLOSE` | `entry` | 逆序撤销注册、取消任务、关闭会话、flush 数据、关闭容器 | 只做逆操作；报告失败 | 创建新单元；吞掉清理失败 |

**装配顺序固定为：**

```text
container → scan → validate → components → configs → messages → data
→ commands → listeners → tasks → ready
```

关闭按严格逆序执行。任何一步失败，已完成的步骤立即逆序回滚，然后抛出聚合后的 `ZeroException`；
插件应当在 `onEnable` 中让异常向上传播，使插件不处于「半启用」状态。

**命令注册是例外。** 命令必须在 `onEnable` 期间一次性注册；在正常启用窗口之外加入的命令可能不会进入
Paper 的命令树。`Zero` 因此在 `ACTIVATE` 末尾一次性安装命令，之后的动态注册一律拒绝（`ZERO-1201`），
并在诊断中建议重启。

#### 3.8.2 线程亲和

| 亲和 | 含义 | 允许的工作 | 实现 |
| --- | --- | --- | --- |
| `GLOBAL` | 服务器主线程 | 所有 Bukkit 状态变更、UI、命令、配置重载 | `RuntimeBackend` 调度到主线程 |
| `ASYNC` | 异步 I/O 线程 | 文件读写、网络、计算；不得触碰 Bukkit 状态 | `RuntimeBackend` 的异步执行器 |
| `CALLER` | 调用者线程 | 纯函数、不可变值构造、字符串渲染 | 不调度 |

规则：

- 每个公开方法必须在 javadoc 声明线程契约；没有声明的 public 方法视为文档缺陷。
- 命令默认 `GLOBAL`；`@Async` 切换到 `ASYNC`；在异步命令里调用 Bukkit 必须通过 `Scheduler.sync(...)`。
- UI 会话只能在 `GLOBAL` 上创建与关闭；玩家退出时由监听器在 `GLOBAL` 清理。
- 数据读在内存索引上同步完成；写进入单写者队列，异步落盘；`close()` 在主线程等待 flush 完成（有超时）。
- 调试开关 `-Dzero.debug.thread=true` 时，`platform` 对必须在主线程的入口做断言；生产环境不做每次调用的线程检查。
- v1 **不实现 Folia 的 REGION/ENTITY 亲和**；`Scheduler` 的公开面不暴露 Bukkit task id，以便后续增加适配器。

#### 3.8.3 热重载语义

| 操作 | 允许 | 不允许 | 报告 |
| --- | --- | --- | --- |
| `reloadConfigs()` | 重新读取已绑定配置；校验失败保留旧快照 | 重建组件、重新注册命令、改数据 schema | 每个文件的结果与失败字段 |
| `reloadMessages()` | 重新装载 catalog，原子替换 | 改变已有 `MessageKey` 的命名空间 | 装载计数与缺失键 |
| 插件 `/reload` | 旧命令置为 inert、记录警告 | 依赖命令树变更生效 | 明确要求重启 |
| 动态注册命令/监听器 | 监听器可以；命令不可以 | 启用后新增命令根 | `ZERO-1201` |

**没有「部分重载」。** 如果某个切片不能重载，`Zero` 必须报告「保留」而不是静默保留旧状态；这与
`DECLARATIVE-API.md` 的重载契约一致。

### 3.9 静态状态、类加载与重定位

| 规则 | 内容 | 原因 | 检查 |
| --- | --- | --- | --- |
| `S1` | 禁止静态可变注册表（以 `Class`/`ClassLoader`/插件/owner 为键） | 每插件一份类，静态状态会造成跨副本不可见或串扰 | ArchUnit + 双实例测试 |
| `S2` | 静态只允许 `static final` 常量、纯函数、不可变单例（无状态） | 降低类加载器泄漏 | 源码扫描 |
| `S3` | 禁止 `ServiceLoader` 与 `META-INF/services` | 多副本、shade、重定位下都不可靠 | 打包检查 |
| `S4` | 禁止包名字符串字面量（如 `"com.ultikits.zero.command"`） | 重定位只改字节码引用，不改字符串 | 源码扫描 + 重定位 IT |
| `S5` | 资源只用绝对路径常量（`/com/ultikits/zero/catalogs/...`） | shade 不重命名资源；相对路径在重定位后失效 | 源码扫描 + 重定位 IT |
| `S6` | 禁止新增全局 executor、全局线程、`ThreadLocal` 未清理 | 关服/重载泄漏 | ArchUnit + 卸载测试 |
| `S7` | 禁止 agent、instrumentation、运行期字节码修改 | 库没有启动参数控制权；与 Paper 更新冲突 | 依赖/源码扫描 |
| `S8` | 禁止运行期下载、`URL.openStream` 到外部主机 | 库没有网络生命周期 | 源码扫描 |
| `S9` | 禁止反射进 CraftBukkit/NMS | 版本耦合、封禁风险 | 源码扫描 |
| `S10` | 只用注入的 `Logger`，禁止 `Bukkit.getLogger()` 与 `System.out` | 便于按插件过滤、避免全局副作用 | 源码扫描 |

**资源策略：** 默认 catalog、默认配置模板放在 `/com/ultikits/zero/catalogs/` 与 `/com/ultikits/zero/defaults/`，
用 `private static final String` 常量引用。重定位后类名变了，资源路径不变，仍可命中；如果消费者用 shade 过滤资源，
诊断会明确报「catalog missing」，而不是静默空消息。

**双副本测试：** 构建两个独立的 `URLClassLoader`，各自加载一份 Zero，创建两个 `Zero` 实例；断言：
静态字段不共享、命令不串、配置不串、关闭一个不影响另一个。这个测试是 `S1`/`S2` 的验收点。

### 3.10 目标包树

```text
com/ultikits/zero/
├── Zero.java                     entry 契约（唯一入口）
├── ZeroBuilder.java              entry 契约（配置与构建）
├── ZeroPlugin.java               entry 契约（JavaPlugin 便捷基类）
├── bootstrap/
│   └── internal/                 装配器、生命周期台账、关闭顺序
├── kernel/
│   ├── runtime/
│   │   ├── package-info.java
│   │   ├── spi/                   RuntimeBackend、TaskHandle、Affinity
│   │   └── internal/              容器实现、扫描器、诊断聚合
│   ├── command/
│   │   ├── package-info.java      命令模型、编译结果
│   │   ├── annotation/            @Command、@Subcommand、@Arg、@Sender 等
│   │   └── internal/              树编译、校验、参数类型注册表
│   ├── config/
│   │   ├── package-info.java      配置模型、约束注解
│   │   ├── spi/                   ConfigCodec
│   │   └── internal/              绑定、快照、校验
│   ├── text/
│   │   ├── package-info.java       Text、Arg、MessageKey、渲染契约
│   │   ├── spi/                   TextBackend
│   │   └── internal/              catalog 索引、locale 链
│   └── data/
│       ├── package-info.java      @Table、@Column、Entity、Repository、Query、Page
│       ├── spi/                   DataStore、Transaction
│       └── internal/              实体元数据、查询编译
├── game/
│   ├── runtime/
│   │   ├── Scheduler.java         GLOBAL/ASYNC 调度入口
│   │   └── package-info.java
│   ├── command/
│   │   ├── CommandContext.java
│   │   ├── CommandResult.java
│   │   ├── spi/                   CommandInstaller
│   │   └── package-info.java
│   ├── text/
│   │   ├── Messages.java          按插件命名空间绑定、发消息
│   │   └── package-info.java
│   ├── item/
│   │   ├── ItemSpec.java
│   │   ├── ItemMarker.java
│   │   ├── Items.java             序列化/反序列化静态门面
│   │   ├── spi/                   ItemRenderer
│   │   └── package-info.java
│   └── ui/
│       ├── Menu.java / Button.java
│       ├── Notice.java / Confirm.java / Form.java
│       ├── UiService.java
│       ├── spi/                   UiBackend
│       └── package-info.java
└── platform/
    ├── paper/
    │   ├── runtime/               调度、注册、日志适配
    │   ├── command/               CommandMap 注册、补全、权限
    │   ├── config/                YAML 读取、注释写入、原子保存
    │   ├── text/                  MiniMessage、catalog、locale
    │   ├── item/                  ItemSpec → ItemStack、PDC
    │   ├── ui/                    箱子菜单、Dialog
    │   └── internal/              不允许被 game/kernel 导入
    └── data/
        ├── json/                  JSON 行存储、索引、原子提交
        ├── jdbc/                  预留（v1.1）
        └── internal/
```

**包树的读法：** 先找 `kernel`/`game` 的契约，再找 `platform` 的实现；`bootstrap` 只出现在入口与装配。
`internal` 不是「私有」的同义词，而是「不属于公开契约，只允许同层或上层导入」。

### 3.11 所有权与评审路由

| 切片 | owner | 对什么负责 | 必须评审的变更 |
| --- | --- | --- | --- |
| `runtime` | runtime owner | 容器、生命周期、台账、调度、诊断 | 阶段顺序、关闭语义、静态状态、注册路径 |
| `command` | command owner | 注解、编译、参数类型、权限、补全、冷却 | 参数类型表、错误码、注册/注销语义 |
| `config` | config owner | 配置模型、约束、YAML 写入、重载 | 注释保留、未知键保留、校验规则 |
| `text` | text owner | 文本模型、catalog、locale、占位符安全 | 缺失键语义、注入防护、catalog 格式 |
| `item` | item owner | ItemSpec、PDC、数据组件、编解码 | 物品身份、marker 稳定性、数量/元数据规则 |
| `data` | data owner | 实体、查询、JSON 存储、事务、并发 | schema 语义、原子性、容量边界、flush |
| `ui` | ui owner | 菜单、Dialog、会话、点击策略 | 点击取消、会话关闭、玩家退出清理 |
| `entry` | maintainer / architecture owner | 入口、装配、关闭、发布物 | 公共入口签名、模块拓扑、发布 POM |

**路由规则：**

- 只改一个切片且不触及公共 API：该切片 owner + 一名评审者；
- 跨切片：所有相关 owner 共同评审，architecture owner 决定边界；
- 公共 API 变更：API owner + maintainer；
- 结构变更（包/层/切片/模块）：ADR + architecture owner + maintainer；
- 发布：release owner 确认 API 索引、迁移表、changelog、javadoc、POM 自包含。

**季度评审：** 复核切片 owner、规则违规趋势、债务台账、公共类型预算、JAR 体积与启动预算。
owner 空缺不阻塞合并，但必须在债务台账登记，不得由「默认无人」长期承担。

---

---

## 4. 规则即代码

规则不是文档里的口号，而是**在正确的时间、以正确的成本被发现的失败**。本章定义规则目录、执行工具、
报告、例外流程与评审清单。总原则：**新项目没有存量债务，因此没有结构基线；任何违规直接失败。**

### 4.1 规则目录

| ID | 规则 | 检查方式 | 阻断 | owner |
| --- | --- | --- | :---: | --- |
| `ARCH-Z01` | `kernel` 不导入 `org.bukkit` / `io.papermc` / `com.mojang` / `net.minecraft`，不调用 `Bukkit.*` | 模块 classpath（编译期）+ ArchUnit | 阻断 | kernel owner |
| `ARCH-Z02` | 层方向：`game → kernel`、`platform → game/kernel`、`bootstrap → 全部`；反向依赖禁止 | 模块依赖（编译期）+ ArchUnit 包级检查 | 阻断 | architecture owner |
| `ARCH-Z03` | 跨切片只允许依赖契约包与 `.spi`，不得依赖 `.internal` | ArchUnit + 包命名 | 阻断 | architecture owner |
| `ARCH-Z04` | 切片之间无环；同一切片内允许包环但必须报告 | ArchUnit `slices().should().beFreeOfCycles()` | 阻断 | architecture owner |
| `ARCH-Z05` | `Bukkit.*` 静态调用只允许出现在 `platform` 与 `bootstrap` | ArchUnit + 源码扫描 | 阻断 | platform owner |
| `ARCH-Z06` | 禁止静态可变注册表；`ThreadLocal` 必须成对清理；禁止跨实例缓存 | 源码扫描 + 双实例测试 + 卸载测试 | 阻断 | runtime owner |
| `ARCH-Z07` | 每个 public 类型有 API 索引条目、状态、`@since`、javadoc；无条目即违规 | 源码扫描 + 索引 diff | 阻断 | API owner |
| `ARCH-Z08` | `.internal` 类型不得出现在 `stable`/`provisional` 的公开签名、字段、泛型参数中 | 源码/字节码扫描 | 阻断 | API owner |
| `ARCH-Z09` | 平台类型不超出 §3.7 清单；禁止反射进 CraftBukkit/NMS | 源码扫描 + 依赖检查 | 阻断 | platform owner |
| `ARCH-Z10` | 禁止包名字符串字面量、相对资源路径、`ServiceLoader`；资源用绝对路径常量 | 源码扫描 + 重定位 IT | 阻断 | architecture owner |
| `ARCH-Z11` | 发布 POM 无 `<dependencies>`；构建期只允许 `paper-api`/Adventure 以 `provided` 出现；禁止 agent/instrumentation | Enforcer + POM 断言 + 源码扫描 | 阻断 | release owner |
| `ARCH-Z12` | 包名禁用语（`utils`/`impl`/`common`/`manager` 等）；契约包必须有 `package-info.java` | 源码扫描 | 阻断 | architecture owner |
| `ARCH-Z13` | 单文件 ≤ 600 行；单个公开类型公开方法 ≤ 20（门面）或 ≤ 30（配置/实体，需登记） | 源码扫描 + 报告 | 阻断 | slice owner |
| `ARCH-Z14` | 所有注册（命令、监听器、任务、UI 会话、数据源）必须走 `RegistrationLedger` | 源码扫描 + 测试 | 阻断 | runtime owner |
| `ARCH-Z15` | `kernel` 测试不加载 Paper；每个切片至少一个无服务器测试 | 独立测试 lane | 阻断 | slice owner |
| `ARCH-Z16` | 禁止运行期下载、`System.exit`、全局 executor、外部进程 | 源码扫描 | 阻断 | architecture owner |
| `GOV-Z01` | 层/切片/模块/公共 API 的结构变更必须有 ADR；决策引用必须可解析 | PR 模板 + 文档扫描 | 阻断 | maintainer |
| `GOV-Z02` | API 索引、弃用台账、迁移表、changelog 必须一致 | 一致性测试 | 阻断 | API owner |
| `GOV-Z03` | 错误码唯一、落在已声明码段，并与错误文档双向一致 | 错误码目录测试 | 阻断 | diagnostics owner |
| `GOV-Z04` | PR 清单、发布清单、变更日志必须齐全；发布 tag 必须签名 | CI + 发布脚本 | 阻断 | release owner |

**规则上限 20 条。** 超过 20 条会把架构治理变成 lint 噪音；新增规则必须先合并或删除一条旧规则，并写 ADR。
每条规则必须有 owner、检查方式、阻断级别与退出条件；没有 owner 的规则不接受。

### 4.2 零基线政策

父项目采用「基线只减不增」来治理历史债务。UltiKits Zero 是**全新项目**，没有历史债务，因此采用更严格的策略：

1. **仓库内不存在结构基线文件。** 不允许 `structure-baseline.json` 之类的「当前违规计数」。
2. **任何违规在 CI 直接失败。** 没有「先合入、后还债」的路径。
3. **例外只能以 ADR + 债务行存在。** 例外不是基线计数，而是「某条规则在某文件/某类型上不适用」的显式、
   有到期日的声明；到期未清理，构建失败。
4. **禁止宽泛排除。** 不接受「整个包」「整个切片」「所有 `public` 方法」级别的排除；排除粒度最多到单个类型或成员。
5. **规则新增即生效。** 新规则合入的同一个 PR 必须让当前代码通过；不允许「新规则 + 基线」同时合入。

这条政策是「严格分层」能够长期成立的前提。父项目的经验说明：一旦允许基线，边界会在一年内退化为建议。

### 4.3 工具链

| 能力 | 工具 | 范围 | 何时运行 |
| --- | --- | --- | --- |
| 包/层/切片依赖、internal 泄漏、平台静态调用 | **ArchUnit** | test scope，读字节码 | 每次 `mvn test` |
| 模块级依赖禁令 | **Maven Enforcer** `bannedDependencies` | 构建期 | 每次 `mvn verify` |
| 发布 POM 自包含 | `maven-flatten-plugin` + POM 断言测试 | `verify` | 每次 `verify` |
| API 索引、`@since`、状态、平台类型清单 | 自研源码扫描器（`src/main/buildtools` 或独立工具） | 构建期 | `verify`，clean checkout 比对 |
| 二进制兼容 | **japicmp** | 从 1.0 起；0.x 只报告 | `verify` |
| 覆盖率 | **JaCoCo** | 每次 `test` | CI 门槛 |
| 测试 | JUnit 5 + AssertJ + MockBukkit | test scope | 每次 PR |
| 真实服务器 | Paper + 示例插件 + 测试脚本 | IT lane | 每次 PR / 夜间 |
| 重定位 | Maven Shade + 示例插件 | IT lane | 每次 PR |
| 自动下载 | Paper + `plugin.yml libraries` + 独立缓存目录 | 夜间 / 手动 | 夜间（需要网络） |
| 格式 | Spotless + google-java-format | 构建期 | 每次 `verify` |
| 源码搜索 | 自研规则扫描（字符串、资源、`Bukkit.*`） | 构建期 | 每次 `verify` |

**不引入** Checkstyle/PMD/Error Prone 全套。新项目应先用 **Spotless 统一格式**，把评审精力留给边界与语义；
Checkstyle 规则集会在早期制造大量与架构无关的噪音。等规则稳定后再评估。

**ArchUnit 与模块的分工：** 模块依赖负责「层」，ArchUnit 负责「切片、internal、平台静态调用、命名」。
两者重叠的部分（如 `game` 不依赖 `platform`）以编译期为准，ArchUnit 只做兜底与报告。

### 4.4 结构报告

每次 CI 生成 `structure-report.md`（人类可读）与 `structure-report.json`（机器可读），作为 PR 附件与发布记录。
至少包含：

- 各层/各切片的文件数、行数、public 类型数；
- 跨切片依赖边 Top 20 与切片环；
- `internal` 泄漏数（公开签名中的 internal 类型）；
- 平台类型越界清单与 `Bukkit.*` 静态调用按包分布；
- 静态可变字段、`ThreadLocal`、`ServiceLoader`、包名字符串的出现次数；
- 单文件 > 600 行、单类型公开方法超预算的清单；
- 规则违规数与规则 ID；
- API 索引 diff（新增/修改/废弃/删除）；
- JAR 体积、依赖树摘要、启动基准结果。

报告本身不阻断（除规则违规），但进入 PR 摘要；趋势比单点更重要。

### 4.5 例外与债务

```text
需要违反一条规则
│
├─ 能否改设计避免？
│   ├─ 能 → 改设计（优先）
│   └─ 不能 ↓
├─ 是否只影响 internal / experimental？
│   ├─ 是 → 可移动/可改；仍要更新结构报告
│   └─ 否 ↓
├─ 写 ADR：背景、决策、后果、替代方案、复核日期
├─ 债务行：ID、规则 ID、类型/成员、owner、创建版本、到期版本、退出条件
├─ 规则专用 allowlist（单类型/单成员，不计数）
└─ 到期未清 → 构建失败；延期需新 ADR
```

**债务台账格式：**

| ID | 规则 | 对象 | 原因 | owner | 创建 | 到期 | 退出条件 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| DEBT-Z001 | ARCH-Z09 | `SomeType` | 第三方 API 只暴露该类型 | platform owner | 0.3.0 | 0.5.0 | 用值对象替换 |
| DEBT-Z002 | ARCH-Z13 | `SomeConfig` | 生成代码 | config owner | 0.3.0 | 0.4.0 | 拆分/生成器调整 |

**冻结规则：**

- 例外不得跨 major；
- 同一个对象不得连续两个 minor 申请同一规则例外；
- 例外到期前一个 minor 必须开始清理，否则 release owner 拒绝发版；
- 例外总量超过 10 条时，暂停新功能，先还债。

### 4.6 PR 评审清单

每个 PR 必须回答：

- [ ] 变更属于哪个层、哪个切片？是否越过层/切片边界？
- [ ] 是否新增 public 类型？是否有 API 索引条目、状态、`@since`、javadoc？
- [ ] 是否把 `.internal` 类型放进了公开签名？
- [ ] 是否新增平台类型、`Bukkit.*` 静态调用、静态可变状态、`ThreadLocal`？
- [ ] 是否新增/修改包名字符串、资源路径、`ServiceLoader`？
- [ ] 是否新增运行时依赖或改变发布 POM？
- [ ] 是否有对应的单元测试/契约测试/真实服务器测试？
- [ ] 是否更新错误码、文档、changelog、迁移表（如适用）？
- [ ] 是否触发结构报告中的新违规或预算超限？
- [ ] 性能预算（启动、JAR 体积、主线程阻塞）是否受影响？

### 4.7 规则变更协议

- **新增规则：** ADR + 实现检查 + 当前代码全绿 + 合并同一 PR；不允许「规则 + 例外」同时进入。
- **删除规则：** ADR 说明为什么不再需要；删除后更新 §4.1、评审清单与结构报告。
- **放宽规则：** 视同删除旧规则 + 新增弱规则，必须 ADR；不得在 PR 中直接改常量。
- **规则编号不复用。** 删除后的编号保留为空位，避免历史讨论无法解析。

---

## 5. 特性范围与 API 草案

> **实现状态说明（0.4.0）**：本节是意图草案，不是可编译的 API 契约。实际签名以
> [`migration/ultitools.md`](migration/ultitools.md)、[`quickstart.md`](quickstart.md) 和
> `compatibility/api-index.json` 为准。部分早期草图（如 `ItemSpec.glint`、`Repository.insert`、
> fluent `Query`、`Confirm.Answer`）已按实现调整。`0.3.0`/`0.4.0` 关闭的缺口以
> [`architecture/ultitools-gap-audit.md`](architecture/ultitools-gap-audit.md) 为准；`0.4.0`
> 新增了 `@UsageLimit`、`ConfigConverter`、`ConfigModel.save`、`Query.limit/offset/LIKE`、
> `PagedMenu`、`Button.refresh`、`Form.onCancel`、`@PlayerCache` 与 `Zero.reload`。


### 5.1 能力矩阵

下表是 UltiTools 的日常能力与 Zero 的对应关系。状态含义：✅ 相同或近似；◐ 简化；⏳ 后续版本；❌ 不做。

| # | 能力 | UltiTools | Zero | 说明 |
| ---: | --- | --- | :---: | --- |
| 1 | 组件扫描与依赖注入 | `@Service`/`@Component`/`@Autowired` | ✅ | 构造器优先，字段兼容；无 AOP |
| 2 | 生命周期回调 | `@PostConstruct`/`@PreDestroy` | ✅ | 关闭时逆序 |
| 3 | 命名 Bean 与接口优先级 | `@Service(priority)` | ✅ | `@Name` + `@Priority` |
| 4 | 条件装配 | `@ConditionalOnConfig` | ❌ | 配置缺失时用默认值，不做条件 Bean |
| 5 | 类型化命令 | `@CmdExecutor`/`@CmdMapping` | ✅ | 改名为 `@Command`/`@Subcommand` |
| 6 | 权限 / OP / 发送者类型 | `@CmdExecutor(permission)`/`@CmdTarget` | ✅ | 注解 + 参数类型推断 |
| 7 | 参数补全 | `@CmdSuggest` | ✅ | 内置 `players`/`worlds`/`materials`/`booleans` + 自定义 |
| 8 | 冷却 | `@CmdCD` | ✅ | 每实例内存；配置绑定 v1.1 |
| 9 | 异步命令 | `@AsyncCommand`/`@RunAsync` | ✅ | `@Async` + `Scheduler.sync` |
| 10 | 自动 usage/help | `handleHelp` | ✅ | 由命令树生成 |
| 11 | 类型化配置 | `@ConfigEntity`/`@ConfigEntry` | ✅ | `@ConfigFile`/`@Entry` |
| 12 | 配置校验 | `@Range`/`@Pattern`/`@Size` | ✅ | 启动失败，字段级错误 |
| 13 | 注释与未知键保留 | 框架注释/操作者覆盖 | ◐ | 只为缺失键写注释；未知键原样保留；不整体重排 |
| 14 | 消息与本地化 | `Messages` + MiniMessage | ✅ | 每玩家 locale、fallback、缺失 key 不抛异常 |
| 15 | 物品构建与 PDC | `ItemSpec`/`ItemMarker`/`Items` | ✅ | 数据组件子集；PDC marker |
| 16 | 表映射与 CRUD | `@Table`/`DataOperator` | ✅ | `@Table`/`Repository` |
| 17 | 流式查询 | `Query<T>` | ✅ | 条件/排序/分页；JSON 内存索引 |
| 18 | 事务 | `@Transactional`（AOP） | ◐ | `transaction(...)` 回调；不做代理事务 |
| 19 | 多后端 | MySQL/SQLite/JSON | ◐ | v1 JSON；v1.1 JDBC（SQLite/MySQL） |
| 20 | 箱子 UI | `Notice`/`Confirm`/`Form`/`Grid` | ◐ | `Menu`/`Button` + `UiService`；Grid v1.1 |
| 21 | Dialog UI | Paper Dialog 适配 | ✅ | notice/confirm/form；回调式 |
| 22 | 调度任务 | `@Scheduled`/`Scheduler` | ✅ | 字面周期；配置绑定 v1.1 |
| 23 | 事件监听 | `@EventListener` | ✅ | 实现 `Listener` 即自动注册 |
| 24 | 玩家缓存 | `@PlayerCache` | ⏳ | v1.1；v1 用普通 `Map` + quit 监听 |
| 25 | 经济 / 传送 / 邮件 / 通知 | `EconomyUtils`/`TeleportService`/`EmailService` | ❌ | 领域服务不进核心；提供 recipe |
| 26 | 模块 / 云 / 面板 / 管理命令 | 模块系统、UltiCloud、`/ul` | ❌ | 库没有运维面 |
| 27 | AOP 事务 / 类重写 | ByteBuddy | ❌ | 引入 agent 与版本耦合，违反零运行期副作用 |
| 28 | 响应式声明式 GUI | `abstracts.gui.declarative` | ❌ | 实验层，范围与生命周期未稳定 |
| 29 | 测试套件 | `ultitools-testkit` | ⏳ | v1.1 评估；v1 用普通 JUnit + 真实服务器脚本 |
| 30 | 指标 / 文档打包 / 迁移检查 | bStats、Maven 插件 | ❌ | 与库的核心价值无关 |

**覆盖结论：** UltiTools 的九项「减少样板代码」核心能力（DI、命令、配置、消息、物品、数据、调度、事件、UI）
在 1.0 全部可用；数据后端为 JSON、事务为编程式、箱子 UI 不含 Grid，这三项是「简化」而不是「缺失」。
模块、云、AOP、管理命令、经济/邮件等领域服务明确不属于本库。

### 5.2 启动与入口

```java
public final class MyPlugin extends JavaPlugin {
    private Zero zero;

    @Override
    public void onEnable() {
        zero = Zero.builder(this)
                .scan("com.example.myplugin")        // 必填：插件自己的包前缀
                .messages("messages")                // 可选：catalog 目录，默认 messages/
                .localeFallback(Locale.US)           // 可选
                .enable();
    }

    @Override
    public void onDisable() {
        if (zero != null) {
            zero.close();
        }
    }
}
```

便捷基类：

```java
public final class MyPlugin extends ZeroPlugin {
    @Override
    protected void configure(ZeroBuilder zero) {
        zero.scan("com.example.myplugin");
    }
}
```

规则：

- `scan` 只扫描**插件自己的 JAR**，按包前缀匹配；不扫描服务端 classpath，不扫描依赖 JAR。
- `enable()` 是唯一装配入口；它执行 `DISCOVER → VALIDATE → ACTIVATE`，成功后 `Zero` 进入 `RUN`。
- `close()` 必须由服务器主线程调用；重复调用是幂等的；关闭后任何服务调用抛 `ZERO-5002`。
- 不提供 `Zero.getInstance()`、`Zero.getPlugin()` 之类的静态访问器；需要插件实例时注入 `JavaPlugin`。
- 构造函数不做 I/O、不注册；`enable()` 失败时抛出聚合的 `ZeroException`，插件应让异常向上传播。

### 5.3 运行时与依赖注入

```java
@Service
public final class ShopService {
    private final Zero zero;
    private final Messages messages;

    @Autowired
    public ShopService(Zero zero, Messages messages) {
        this.zero = zero;
        this.messages = messages;
    }

    @PostConstruct
    void init() {
        // 容器完成后调用；可以读配置、打开缓存
    }

    @PreDestroy
    void shutdown() {
        // close() 逆序调用；不得依赖其他 Bean 仍然可用
    }
}
```

| 注解 / 类型 | 位置 | 语义 |
| --- | --- | --- |
| `@Component` | `kernel.runtime` | 可被扫描的组件；默认单例 |
| `@Service` | `kernel.runtime` | `@Component` 的语义别名，强调领域服务 |
| `@Autowired` | `kernel.runtime` | 构造器（优先）、字段、方法；`required=false` 允许为空 |
| `@Name` | `kernel.runtime` | 命名 Bean，用于同类型多实现 |
| `@Priority` | `kernel.runtime` | 同接口多实现时的选择优先级；高者优先 |
| `@PostConstruct` | `kernel.runtime` | 依赖注入完成后调用一次 |
| `@PreDestroy` | `kernel.runtime` | 关闭时调用一次；逆序 |
| `@Scheduled` | `kernel.runtime` | 组件方法上的周期任务；`close()` 取消；`async` 可选 |
| `Zero` | 根包 | 注入根对象；提供 `scheduler()`、`messages()`、`data(...)`、`ui()` |
| `JavaPlugin` | 根包 | 注入宿主插件 |

规则：

- 构造器注入优先；字段注入只用于可选依赖或框架自身。
- 循环依赖在 `VALIDATE` 阶段拒绝（`ZERO-4101`），不做代理破解。
- 同一个接口多个实现且没有 `@Priority`/`@Name` 时拒绝注入（`ZERO-4102`），不静默选第一个。
- `@PostConstruct` 抛异常视为激活失败，已创建 Bean 逆序关闭。
- 容器不提供运行时 `getBean` 查找；需要动态获取时注入 `BeanProvider`（仅 `game` 契约，v1.1 评估）。
- 组件类必须是 `public` 或包内可访问的顶层类；非静态内部类、匿名类、非 public 构造器一律拒绝，并在诊断中说明。

### 5.4 命令

```java
@Command(
    name = "shop",
    aliases = {"s"},
    permission = "shop.use",
    description = "Buy and sell items"
)
public final class ShopCommand {
    @Autowired private ShopService shops;
    @Autowired private Messages messages;

    @Subcommand("buy <item> [amount]")
    @Cooldown(3)
    public void buy(@Sender Player player,
                    @Arg(value = "item", suggest = "materials") Material item,
                    @Arg(value = "amount", defaultValue = "1") int amount) {
        shops.buy(player, item, amount);
    }

    @Subcommand("sell <item>")
    @Async
    public void sell(@Sender Player player,
                     @Arg(value = "item", suggest = "materials") Material item) {
        shops.sell(player, item);
    }
}
```

**支持的参数类型：**

| 类型 | 解析来源 | 备注 |
| --- | --- | --- |
| `String` | 原样 | 贪婪参数必须是最后一个 |
| `int` / `long` / `double` / `float` | 数字解析 | 失败给 `ZERO-1103` |
| `boolean` | `true`/`false` | 也接受 `on`/`off` |
| `enum` | 枚举常量名，忽略大小写 | 补全自动生成 |
| `UUID` | 标准 UUID | 失败给 `ZERO-1103` |
| `Player` | 在线玩家名 | 不在线给 `ZERO-1104` |
| `OfflinePlayer` | 名字或 UUID | 可能触发阻塞查询；建议异步命令 |
| `World` | 世界名 | 不存在给 `ZERO-1104` |
| `Material` / `NamespacedKey` | 注册表 | 补全使用内置 `materials` |
| `Duration` / `Ticks` | `10s`、`5m`、`20t` | 纯值解析 |
| `Text` / `String[]` | 剩余参数（贪婪） | 只允许出现在末尾 |
| 自定义 `ArgumentType<T>` | 注册 `ArgumentType<T>` 实现 | v1 通过 `ZeroBuilder.argument(...)` 注册 |

**命令语义：**

- **注册：** 通过 `CommandMap#register` 安装；不需要在 `plugin.yml` 的 `commands` 节声明。
  这让 `libraries` 模式不需要修改消费者描述符。`close()` 从 `CommandMap#getKnownCommands()` 移除条目，
  并把命令对象置为 inert；`/reload` 后旧命令不再执行，新命令需要重启。
- **权限：** `@Command(permission=...)` 是根权限；方法级 `@Subcommand(permission=...)` 可覆盖。空权限表示不检查。
  `requireOp` 只作为显式选项，不默认开启。
- **发送者：** 参数类型为 `Player` 时自动要求玩家；`CommandSender` 接受控制台；`@Sender` 标记的参数不参与路由。
- **补全：** 内置键 `players`、`worlds`、`materials`、`booleans`；自定义键通过 `ZeroBuilder.suggestion(key, provider)`
  注册。补全必须尊重权限与发送者类型。
- **冷却：** 内存级，按「UUID + 路由」键；`@Cooldown(3)` 表示 3 秒。配置绑定与跨服冷却 v1.1。
- **异步：** `@Async` 在 `ASYNC` 亲和执行；默认向发送者显示一次 “Processing…”（catalog 可覆盖）；
  在异步线程调用 Bukkit 必须通过 `Scheduler.sync`；异常回到主线程报告。
- **帮助：** 无参数调用根命令时打印自动生成的 usage 与子命令列表；`@Subcommand` 的 usage 来自格式字符串。
- **错误：** 参数解析失败、权限不足、冷却中、发送者类型不符都有独立错误码与 catalog key；
  不把异常栈直接发给玩家。
- **校验：** 路由重复、贪婪参数不在末尾、参数缺少 `@Arg`、非 public 方法、类没有无参构造器、未知补全键，
  全部在 `VALIDATE` 阶段聚合报告。

### 5.5 配置

```java
@ConfigFile("config.yml")
public final class ShopConfig extends ConfigModel {
    @Entry(path = "shop.enabled", comment = "Enable the shop.")
    private boolean enabled = true;

    @Entry(path = "shop.max-items")
    @Range(min = 1, max = 64)
    private int maxItems = 16;

    @Entry(path = "shop.currency")
    @Pattern("[A-Z_]+")
    private String currency = "GOLD_INGOT";
}
```

| 注解 | 位置 | 语义 |
| --- | --- | --- |
| `@ConfigFile` | 类 | 相对插件数据目录的文件路径；禁止 `..` 与绝对路径 |
| `@Entry` | 字段 | 路径、注释；空路径用字段名 |
| `@Range` | 字段 | 数值上下界 |
| `@Pattern` | 字段 | 字符串正则 |
| `@Size` | 字段 | 字符串/集合长度 |
| `@NotEmpty` | 字段 | 非空 |

**语义：**

- **读取：** 支持嵌套键与扁平点号键；同一路径两种写法并存时拒绝（`ZERO-2101`），即使值相同。
- **写入：** 只为缺失键插入「键 + 注释 + 默认值」；不重排、不删除未知键、不改写已有注释。
  实现是行级编辑 + YAML 解析校验，不做整文件重新序列化。
- **校验：** 激活时校验全部字段；失败拒绝启用，报告 `文件:路径:原因`；不写回操作者文件。
- **重载：** `config.reload()` 重新读取；失败保留旧快照并报告；不重建组件。
- **默认值：** 字段初始值即默认值；`null` 不是合法默认（除可选字段显式 `@Nullable`）。
- **不支持：** 配置继承、环境变量插值、远程配置、配置迁移器（v1）；这些会把配置变成另一门语言。

### 5.6 文本与消息

```java
messages.send(player, messages.key("shop.bought"),
        Arg.string("item", item.name()),
        Arg.number("price", price));
```

catalog 布局：

```text
plugins/MyPlugin/messages/en.yml
plugins/MyPlugin/messages/zh.yml
plugins/MyPlugin/messages/ja.yml
```

```yaml
shop:
  bought: "<green>Bought <white><item></white> for <gold><price></gold>."
  cooldown: "<red>Wait <seconds>s before using this again."
```

**查找链：** 请求的 key → 玩家 locale → fallback locale → source locale → 返回 key 本身。
缺失 key 只记录一次 WARNING（按 key + locale 去重），**永不抛异常**。

**安全规则：**

- `Arg.string`/`Arg.number` 的值默认**不解析 MiniMessage**；玩家名、物品名里的 `<red>` 会被转义。
- 只有 `Arg.parsed(...)` 或 `Text.parsed(...)` 才解析标记；调用方必须确认来源可信。
- catalog 文件由插件作者提供，视为可信模板；操作者覆盖文件在加载时做语法校验，失败保留旧 catalog。
- 控制台与 `Audience` 使用同一渲染路径；不拼接 legacy `§` 颜色。

**API：**

| 类型 | 层 | 用途 |
| --- | --- | --- |
| `Text` | kernel | 字面文本或「key + 参数」的不可变值 |
| `Arg` | kernel | 命名占位符；`string`/`number`/`parsed` |
| `MessageKey` | kernel | `namespace:path`；命名空间由 `Zero` 绑定 |
| `Messages` | game | 按插件命名空间发送/渲染；接受 `Audience` |
| `TextBackend` | kernel.spi | MiniMessage 渲染与 catalog 装载端口 |

### 5.7 物品

```java
ItemStack sword = zero.items().render(ItemSpec.builder(Material.DIAMOND_SWORD)
        .name(Text.parsed("<gold>Blade of Zero"))
        .addLore(Text.plain("Right-click to open the shop."))
        .glint(true)
        .marker(new NamespacedKey(plugin, "shop-item"), PersistentDataType.STRING, "blade")
        .build(), player);
```

| 能力 | 语义 |
| --- | --- |
| `ItemSpec` | 不可变描述：材质、数量、名称、lore、模型、发光、隐藏 tooltip、数据组件、marker |
| `ItemMarker` | PDC 值；命名空间必须是插件自己的；不允许存可变容器 |
| `ItemRenderer` | 注入服务；把 `ItemSpec` 渲染成 `ItemStack`；需要 viewer 时用于本地化 |
| `Items` | 静态门面：`encode`/`decode`（Base64 + 长度前缀）用于持久化，不用于跨服传输协议 |
| 数据组件 | 只暴露经过白名单的 `DataComponentType`；未知类型走 `data(...)` 原始入口并在文档标注风险 |

**规则：** 不直接操作 NBT 字符串；不复制 `ItemMeta` 后忘记 `setItemMeta`；数量与空物品在渲染时统一校验；
PDC key 必须带插件命名空间，避免两个插件抢同一个键。

### 5.8 数据

```java
@Table("zero_orders")
public final class Order extends Entity<String> {
    @Column("player_id") private String playerId;
    @Column("item")      private String item;
    @Column("amount")    private int amount;

    public Order() {} // 反序列化需要
}

Repository<Order> orders = zero.data(Order.class);
orders.insert(order);

List<Order> page = orders.query()
        .where("player_id").eq(playerId)
        .orderBy("amount").desc()
        .page(1, 20)
        .list();
```

**JSON 布局：**

```json
{
  "version": 1,
  "table": "zero_orders",
  "rows": [
    {"id": "3f2c...", "player_id": "3f2c...", "item": "DIAMOND", "amount": 3}
  ]
}
```

**语义：**

- 文件位于 `plugins/<Plugin>/data/<table>.json`；表名只允许 `[a-z0-9_]+`，禁止路径分隔符（`ZERO-3101`）。
- 启动时全量加载到内存索引；查询在内存完成；写进入单写者队列，异步落盘。
- 原子写：写临时文件 → `fsync` → 原子 `rename`；失败保留旧文件并报告。
- 损坏恢复：解析失败时把原文件重命名为 `<table>.corrupt-<timestamp>`，以空表启动并给出 `ZERO-3102`；
  不静默丢数据，也不自动覆盖。
- `close()` 在主线程等待 flush（默认 5 秒超时，可配置）；超时记录未落盘行数。
- `transaction(...)`：回调内的插入/更新/删除先在内存暂存，提交时一次原子写；异常回滚内存。
  **不提供跨表事务**；需要跨表原子性时使用 v1.1 的 JDBC 后端。
- **容量边界：** 单表建议 ≤ 100,000 行、文件 ≤ 50 MB；超过时文档建议迁移到 JDBC。v1 不做自动分片。
- **schema：** v1 不做迁移；新增列读取为默认值，缺失列不删除文件中的未知字段；重命名列需要手工迁移。
- **ID：** `String` 默认 UUID，`Long` 默认自增（仅单机 JSON）；`Entity<ID>` 提供 `getId`/`setId`。

### 5.9 UI

```java
Menu menu = Menu.builder(Text.parsed("<dark_gray>Shop"), 3)
        .button(13, ItemSpec.builder(Material.EMERALD)
                .name(Text.parsed("<green>Buy"))
                .build(), click -> shops.buy(click.player(), Material.DIAMOND, 1))
        .build();

zero.ui().open(player, menu);
```

Dialog：

```java
zero.ui().confirm(player,
        Confirm.builder(Text.parsed("<red>Delete this item?"))
                .yes(Text.plain("Delete"))
                .no(Text.plain("Cancel"))
                .build(),
        answer -> {
            if (answer == Confirm.Answer.YES) {
                shops.delete(player);
            }
        });
```

**语义：**

- 箱子菜单在 `GLOBAL` 线程创建；点击默认取消（`InventoryClickEvent#setCancelled(true)`），除非按钮显式允许。
- 会话按玩家保存；玩家退出、插件关闭、服务器停止时关闭并清理；关闭回调只调用一次。
- 菜单内容不可变；需要动态刷新时重新 `open` 或使用 v1.1 的 `Menu#refresh`。
- Dialog 使用 Paper 的 Dialog API；`notice`/`confirm`/`form` 是三个值对象 + 回调；不暴露原始 Dialog 构建器。
- 不做拖拽/转移策略、槽位守恒、响应式声明式 GUI；这些是 UltiTools 的复杂层，Zero 明确不覆盖。
- 不允许在点击回调里直接改库存而不关闭/刷新；文档给出三种安全模式（关闭后改、刷新、异步后回到主线程）。

### 5.10 调度与事件

```java
zero.scheduler().runLater(Ticks.of(20), () -> player.sendMessage(Text.plain("1s")));
zero.scheduler().runRepeating(Ticks.of(20), Ticks.of(20), task -> {
    if (done()) task.cancel();
});
```

```java
@Component
public final class JoinListener implements Listener {
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // 自动注册；close() 时注销
    }
}
```

**语义：**

- `@Scheduled(delay=..., period=..., async=...)` 在组件方法上；任务句柄由 `Zero` 持有，关闭时取消。
- 周期为字面 tick；配置绑定（`periodKey`/`delayKey`）v1.1。
- 事件：实现 `Listener` 的组件自动注册；不引入自定义事件注解；`@EventHandler` 的 Bukkit 语义保持不变。
- 监听器异常由平台记录，不传播到其他监听器；命令/任务异常由 `Zero` 记录并回执发送者。
- 任务不得跨 `close()` 存活；关闭后新任务抛 `ZERO-5002`。

### 5.11 诊断与错误码

启动报告示例：

```text
[UltiKits Zero] Scanned 42 classes in 38 ms: 6 components, 2 commands (5 routes),
                1 table, 1 config, 3 listeners.
[UltiKits Zero] ZERO-1103 /shop buy <item>: unknown argument type 'Foo'
                at com.example.ShopCommand#buy(ShopCommand.java:23)
[UltiKits Zero] Disabled: 1 declaration error. Fix the declaration and restart.
```

**码段：**

| 码段 | 范围 | 示例 |
| --- | --- | --- |
| `ZERO-1xxx` | 声明与注册 | 1101 重复路由；1102 非 public 子命令；1103 未知参数类型；1104 发送者/目标不符；1201 启用后注册命令 |
| `ZERO-2xxx` | 配置 | 2101 同一键两种写法；2102 校验失败；2103 文件不可写 |
| `ZERO-3xxx` | 数据 | 3101 非法表名；3102 文件损坏；3103 原子写失败；3104 事务超时 |
| `ZERO-4xxx` | 容器 | 4101 循环依赖；4102 多实现无优先级；4103 构造器不可访问 |
| `ZERO-5xxx` | 生命周期与环境 | 5001 非主线程关闭；5002 已关闭；5003 不支持的 Paper 版本；5004 缺少 catalog |

**规则：**

- 每个错误码必须有：一行摘要、触发条件、修复建议、对应测试；缺一不可（`GOV-Z03`）。
- 声明期错误聚合后一次性抛出；运行期错误记录带上下文的日志，并向命令发送者回执简版。
- 日志使用注入的 `Logger`；格式 `[UltiKits Zero] <code> <message>`；不打印玩家隐私数据。
- 诊断报告可被 CI 快照测试：同一个错误声明必须生成同样的码与定位。

### 5.12 从 UltiTools 迁移

| UltiTools | Zero | 备注 |
| --- | --- | --- |
| `UltiToolsPlugin` / `@UltiToolsModule` | `JavaPlugin` + `Zero.builder(this)` | 不再有模块宿主 |
| `@Service` / `@Component` / `@Autowired` | 同名 | 包名不同 |
| `@CmdExecutor(alias=...)` | `@Command(name=..., aliases=...)` | 类不再继承 `BaseCommandExecutor` |
| `@CmdMapping(format=...)` | `@Subcommand("...")` | 格式语法保持 |
| `@CmdParam("x")` | `@Arg("x")` | 支持 `defaultValue`/`suggest` |
| `@CmdSender` | `@Sender` | 语义相同 |
| `@CmdTarget` | 参数类型推断 + `@Sender` | 少一个注解 |
| `@ConfigEntity("...")` / `@ConfigEntry` | `@ConfigFile("...")` / `@Entry` | 继承 `ConfigModel` |
| `@Table` / `@Column` | 同名 | 无需迁移列名 |
| `BaseDataEntity<String>` | `Entity<String>` | 提供 `getId`/`setId` |
| `DataOperator<T>` | `Repository<T>` | CRUD 同名；查询改成 `query()` |
| `Messages` / `MessageKey` / `Text` / `Arg` | 同名 | API 更窄 |
| `ItemSpec` / `ItemMarker` / `ItemRenderer` | 同名 | 数据组件子集 |
| `@Scheduled` | 同名 | 属性更少 |
| `@EventListener` | `@Component` + `Listener` | 少一个注解 |
| `UltiToolsAPI.connect(this)` | 无 | Zero 不需要连接 |
| `EconomyUtils` / `TeleportService` / `EmailService` | 无 | recipe，不进核心 |

完整示例见附录 B。

---

---

## 6. 项目规范与约束

本章是 UltiKits Zero 仓库的宪章。规范分三类：

- **必须（MUST）**：违反即阻断合并或发布，必须有自动化检查或强制评审；
- **应当（SHOULD）**：默认遵循，偏离需在 PR 中说明理由；
- **可以（MAY）**：允许的选择，不构成评审争议。

每条规范必须能追溯到 §4 的规则、CI 检查或 §4.6 的评审项；没有落点的规范不写进本章。

### 6.1 语言、命名与源码形态

| 项 | 规则 | 强度 |
| --- | --- | --- |
| 代码语言 | 标识符、注释、javadoc、提交信息、PR 标题英文优先 | 必须 |
| 用户文本 | catalog 可以包含中文/日文等；代码不硬编码玩家可见文本 | 必须 |
| 包名 | 全小写；`com.ultikits.zero.<layer>.<slice>[.spi][.internal]` | 必须 |
| 类型名 | 名词或名词短语；接口不加 `I` 前缀；实现不叫 `*Impl` | 必须 |
| 方法名 | 动词开头；布尔返回 `is`/`has`/`can`；避免 `handle`/`process` 这类无信息动词 | 应当 |
| 公开类型禁用词 | `Utils`、`Util`、`Helper`、`Manager`、`Impl`、`Common` | 必须 |
| 文件 | 一个顶层类型一个文件；文件名 = 类型名 | 必须 |
| 常量 | `static final` + `UPPER_SNAKE`；禁止魔法数字与魔法字符串 | 必须 |
| 导入 | 禁止通配符导入；禁止未使用导入 | 必须 |
| `var` | 仅当右侧类型在同行显而易见时使用 | 应当 |
| 格式 | Spotless + google-java-format；4 空格；行宽 120 | 必须 |
| 测试命名 | `*Test`（单元）、`*IT`（真实服务器）；夹具放 `com.ultikits.zero.testfixtures` | 必须 |

**禁止的源码形态：**

- 匿名 `Thread`、`Timer`、全局 `ExecutorService`；
- `System.out`/`System.err`、`printStackTrace()`；
- 空 `catch`、只记录 `e.getMessage()` 的 catch；
- `setAccessible(true)` 进 JDK 内部或服务端实现；
- `Class.forName("com.ultikits.zero...")` 之类的包名字符串；
- `getClass().getResource("relative.yml")`；
- `META-INF/services`、`ServiceLoader`；
- 公开可变字段（常量除外）；
- 返回内部可变集合（`List.copyOf`/`Set.copyOf`/不可变视图）。

### 6.2 包、可见性与依赖方向

| 项 | 规则 |
| --- | --- |
| 契约包 | 切片根包 + `.spi`；必须有 `package-info.java`，写明受众、生命周期、线程、API 状态 |
| 实现包 | `.internal`；默认 package-private；只有 `bootstrap` 需要实例化时才 `public` |
| `public` 默认值 | 不默认 `public`；只有进入 API 索引的类型才 `public` |
| 根包 | 只放 `Zero`、`ZeroBuilder`、`ZeroPlugin` 三个类型 |
| 跨层 | 只允许沿 §3.2 的矩阵；反向依赖由模块图阻断 |
| 跨切片 | 只允许契约包；`.internal` 只允许同层或 `bootstrap` |
| 平台类型 | 只允许 §3.7 清单内的类型进入公开签名 |
| 平台静态调用 | 只允许 `platform` 与 `bootstrap` 调用 `Bukkit.*` |
| 模块 | `kernel` 无 `paper-api`；`game` 无 `platform`；`platform` 无 `bootstrap` |

**包内组织：** 一个包只回答一个问题。`kernel.command` 放命令模型与编译结果，不放参数解析器实现；
`platform.paper.command` 放注册、补全、权限与参数解析，不放命令模型。模型与机制的边界就是层边界。

### 6.3 空值、不可变与值语义

| 项 | 规则 |
| --- | --- |
| 空值注解 | 公开参数/返回值必须有 `@NotNull`/`@Nullable`（JetBrains）；边界用 `Objects.requireNonNull` |
| `Optional` | 只用于返回值；不用于字段、参数、集合元素 |
| 集合 | 不返回 `null` 集合；空集合代替；公开集合必须不可变或防御性复制 |
| 值对象 | 优先 `record` 或 `final` 类；构造后不可变；`equals`/`hashCode` 与值语义一致 |
| 可变对象 | 只在明确的会话/构建器中使用；不跨线程共享可变状态 |
| Builder | `build()` 返回不可变对象；构建后修改 builder 不影响已构建对象 |
| 数组 | 不暴露内部数组；复制进出 |
| 时间/ID | 用 `Duration`/`UUID` 等值类型，不传裸 `long` 毫秒/字符串 |

### 6.4 异常、诊断与日志

| 项 | 规则 | 强度 |
| --- | --- | --- |
| 异常类型 | 运行时错误统一 `ZeroException`，携带 `ErrorCode`；平台 I/O 可在适配器内转译 | 必须 |
| 声明期错误 | 聚合后一次性抛出；不得「第一个错误就返回」；不得静默跳过 | 必须 |
| 检查异常 | 不在公开 API 抛 checked exception；平台边界内处理或包装 | 必须 |
| 捕获 | 禁止空 catch；捕获后必须记录上下文或转译；禁止 `printStackTrace` | 必须 |
| 日志器 | 只用 `Zero` 注入的 `Logger`；禁止 `Bukkit.getLogger()`、`System.out` | 必须 |
| 级别 | 激活失败 SEVERE；可恢复 WARNING；生命周期 INFO；排障 FINE | 应当 |
| 格式 | `[UltiKits Zero] <ZERO-CODE> <message>`；消息不包含密码/token/完整路径 | 必须 |
| 玩家回执 | 命令/UI 错误给发送者简版消息；完整细节进日志 | 必须 |
| 隐私 | 日志中的玩家名/UUID 可用于排障，但不记录聊天内容与 IP | 必须 |

**错误码规则：**

- 每个码有唯一四位编号，落在 §5.11 的码段；
- 每个码有一页文档（摘要、触发条件、修复建议、示例）；
- 每个码至少一个测试；
- 新增码必须同步更新错误目录；缺页阻断发布（`GOV-Z03`）。

### 6.5 线程与生命周期

| 项 | 规则 |
| --- | --- |
| 线程契约 | 每个公开方法在 javadoc 写明 `GLOBAL`/`ASYNC`/`CALLER`；没有声明的 public 方法视为缺陷 |
| 主线程 I/O | 禁止在 `GLOBAL` 做阻塞 I/O；配置首读允许在启用阶段，数据 flush 允许在关闭阶段且有超时 |
| 异步 | 只通过 `Scheduler`/`RuntimeBackend`；禁止裸线程与 `ForkJoinPool.commonPool` |
| Bukkit 调用 | 异步线程访问 Bukkit 状态前必须 `Scheduler.sync(...)`；文档在 API 上标注 |
| 关闭 | `close()` 主线程、幂等、逆序；关闭后服务抛 `ZERO-5002` |
| 注册 | 所有注册走 `RegistrationLedger`；禁止直接 `registerEvents`/静态 map |
| `ThreadLocal` | 必须 `try/finally` 清理；新增需评审 |
| 重载 | 只支持配置/消息重载；命令与组件不重建；报告「保留」而不是静默 |

### 6.6 依赖与构建

| 类别 | 允许 | 约束 |
| --- | --- | --- |
| 主源码编译 | `io.papermc.paper:paper-api`（`provided`） | `game`/`platform`/`bootstrap` |
| 主源码编译 | `net.kyori:adventure-api`、`adventure-key`（`provided`） | 仅 `kernel`/`game`/`platform`；由 Paper 提供 |
| 注解 | JetBrains annotations（`provided`，随 paper-api） | 不打包 |
| 测试 | JUnit 5、AssertJ、ArchUnit、MockBukkit、Awaitility（按需） | 不进发布物 |
| 构建插件 | Maven 官方插件、Shade、Flatten、Spotless、JaCoCo、japicmp | 版本固定 |
| 禁止 | Lombok、注解处理器、AOP agent、字节码库、数据库驱动、日志实现、Guava 直接依赖 | 无例外；新增需 ADR |

**发布物硬约束：**

1. 坐标固定为 `com.ultikits:UltiKits-Zero`；
2. 发布 POM 无 `<dependencies>`、无未发布的 `<parent>`；
3. JAR 内不包含任何第三方类（`org/bukkit`、`net/kyori`、`com/google` 等）；
4. JAR ≤ 1 MB；超过时先解释再发版；
5. 附 `-sources` 与 `-javadoc`；
6. 构建可复现（`project.build.outputTimestamp`、固定插件版本、固定 JDK 25）；
7. 不发布 `-SNAPSHOT` 给消费者；快照只用于 main 分支内部验证。

**Enforcer 规则（草案）：**

```xml
<bannedDependencies>
  <excludes>
    <exclude>org.bukkit:bukkit</exclude>
    <exclude>org.spigotmc:spigot-api</exclude>
    <exclude>com.mojang:*</exclude>
    <exclude>net.minecraft:*</exclude>
    <exclude>org.projectlombok:*</exclude>
  </excludes>
</bannedDependencies>
<requireUpperBoundDeps/>
```

**构建命令：**

```bash
mvn -B -ntp verify                 # 全部门禁
mvn -B -ntp -pl ultikits-zero-kernel test   # 纯内核 lane，无 Paper
mvn -B -ntp -pl ultikits-zero-distribution package  # 发布 JAR
```

### 6.7 测试规范

| lane | 范围 | 工具 | 运行时机 | 预算 |
| --- | --- | --- | --- | --- |
| `kernel-unit` | kernel 契约、容器、诊断、命令编译 | JUnit 5 + AssertJ + fake 端口 | 每次 PR | < 30 s |
| `game-contract` | game 契约、ArchUnit、API 索引 | JUnit + ArchUnit | 每次 PR | < 60 s |
| `platform-contract` | 每个端口一套契约测试 | MockBukkit + fake | 每次 PR | < 90 s |
| `distribution-it` | 真实 Paper + 示例插件 | Paper + 脚本 | 每次 PR / 夜间 | < 5 min |
| `relocation-it` | shade + relocate + 启动 | Shade + Paper | 每次 PR | < 5 min |
| `autodownload-it` | `plugin.yml libraries` + 独立缓存 | Paper + 网络 | 夜间/手动 | < 10 min |
| `compat-build` | API 索引、japicmp、POM | Maven 插件 | `verify` | 阻断 |
| `docs-build` | 链接、错误目录、javadoc | 脚本 | `verify` | 阻断 |

**测试规则：**

- 每个端口（§3.5）有一套抽象契约测试，fake 与真实适配器共同继承；
- kernel 测试的 classpath 必须没有 `paper-api`；用 Maven 模块隔离，不靠排除；
- 真实服务器测试使用支持的 Paper 版本；不复用 UltiTools 的 testkit；
- 夹具放独立包，模拟第三方代码，不使用生产包名；
- `@Disabled` 必须带 issue 链接；flaky 测试隔离并登记，不允许永久重跑掩盖；
- 覆盖率 ≥ 70% 行；kernel 与端口优先「契约覆盖」而不是行覆盖；
- 每个 bug 修复必须有回归测试；每个错误码必须有触发测试；
- 双副本测试：两个 classloader、两个 `Zero` 实例，验证无静态串扰；
- 启动基准：100 个组件 + 20 条命令 + 10 张表，扫描与激活 < 100 ms（CI 机器允许 2× 波动）。

### 6.8 API 规范

**状态机：**

```text
experimental → provisional → stable → deprecated → removed
```

| 状态 | 含义 | 兼容承诺 | 晋升条件 |
| --- | --- | --- | --- |
| `experimental` | 0.x 默认；可能改 | 无 | 采用 + 反馈 + 测试 |
| `provisional` | 方向稳定，细节可能改 | 一个 minor 内不删除 | 2 个 minor 公开存在 + 文档 + 测试 |
| `stable` | 1.0 起的承诺面 | SemVer | API owner 批准 |
| `deprecated` | 保留但将删除 | 至少一个 minor | 替代 API + 迁移记录 |
| `removed` | 删除 | 只在大版本 | 走完 deprecated 期 |

**规则：**

- 1.0 的 public 类型 ≤ 60；每个切片的公开面在 API 索引中可见；
- 每个 public 类型有 `@since`、受众、生命周期、线程契约、错误语义；
- 不暴露 `.internal` 类型；不暴露平台机制类型；
- 不返回可变内部集合；不使用 `public` 字段（常量除外）；
- 废弃必须 `@Deprecated(forRemoval=true)` + 替代 API + 迁移页 + 至少一个 minor；
- 同一版本不得「先废弃再删除」；安全漏洞例外需 ADR；
- `japicmp` 自 1.0 起阻断；0.x 只报告，但迁移表仍要更新。

**结构变更决策树：**

```text
要移动/重命名/拆分一个类型或包
│
├─ 在 .internal 且非公开 ABI？
│   └─ 直接移动：更新引用、测试、结构报告
│
├─ experimental？
│   └─ 一个 minor 通知 + 索引更新 + 迁移行（若可能被使用）
│
├─ provisional？
│   └─ deprecated + 转发壳/适配 + 一个 minor + 迁移行
│
└─ stable？
    └─ 只能大版本：新类型 + 旧类型转发壳 + 至少一个 minor
       + japicmp 排除（登记）+ 迁移行 + 文档 + 测试
```

**禁止：** 大爆炸重命名；用 `@ApiStatus.Internal` 当「可随便移动」许可；为过 japicmp 加整包排除；
同一 release 既废弃又删除；无到期日的「临时双包」。

### 6.9 Git、PR 与发布

| 项 | 规则 |
| --- | --- |
| 分支 | `feat/<slice>-<desc>`、`fix/<slice>-<desc>`、`docs/<desc>`、`chore/<desc>`；禁止直推 main |
| 提交 | Conventional Commits，scope 用切片名：`feat(command): ...`；一个提交一件事 |
| PR 大小 | 应当 ≤ 400 行净变更；结构性 PR 例外，必须在描述中说明 |
| PR 模板 | 层/切片、规则清单、API 索引、测试、文档、changelog、性能影响 |
| 评审 | 切片 owner + 一名评审者；跨切片加相关 owner；API/结构变更加 maintainer |
| 必需检查 | build、kernel lane、ArchUnit、API 索引、覆盖率、distribution IT、relocation IT、docs |
| 合并 | squash；保留 PR 号；不 force-push 共享分支 |
| 发布 | tag `vX.Y.Z`，签名；Central；sources/javadoc；changelog；发布说明列 API diff |
| 版本 | SemVer；0.x 实验；1.0 冻结公开面；快照只用于 main 内部 |

**发布清单：**

- [ ] 版本号单一来源；POM、`Zero.VERSION`、文档一致；
- [ ] `mvn verify` 全绿，包括 japicmp（1.0 起）与 POM 自包含；
- [ ] 发布 JAR ≤ 1 MB、无第三方类、无 `META-INF/services`；
- [ ] API 索引、迁移表、弃用台账、changelog 一致；
- [ ] 真实 Paper IT、relocation IT、双副本测试通过；
- [ ] 文档、javadoc、快速开始、错误目录更新；
- [ ] tag 签名，release notes 列 breaking/新增/修复；
- [ ] 发布后验证 Central 坐标可解析，并在干净目录跑一次 `libraries` 安装。

### 6.10 文档规范

| 文档 | 受众 | 单一事实源 | 更新触发 | owner |
| --- | --- | --- | --- | --- |
| `README.md` | 插件作者 | 快速开始、三种接入、能力表 | API/用法变化 | release owner |
| `docs/` 指南 | 插件作者 | 教程、cookbook、迁移 | 功能变化 | docs owner |
| javadoc | 插件作者 | 方法级契约（线程/错误/生命周期） | 每个 public 变更 | API owner |
| `ARCHITECTURE.md` | 维护者 | 层/切片/规则 | 结构决策 | architecture owner |
| `PROJECT.md` | 编码 agent | 仓库不变量、构建/CI | 流程变化 | maintainer |
| `COMPATIBILITY.md` | 插件作者 | 行为与版本承诺 | 每个 release | release owner |
| `docs/adr/` | 维护者 | 决策记录 | 每个结构/API 决策 | decision owner |
| 错误目录 | 插件作者/运维 | 错误码语义 | 每个新码 | diagnostics owner |
| API 索引 | 工具/评审 | public 类型与状态 | 每次构建 | API owner |

**规则：**

- 同一事实只写一处；其他地方链接，不复制；
- 文档中的数字必须给复核命令或快照日期；
- 设计文档头部必须有状态、基线、范围、非目标、复核方法；
- 代码/行为变更与文档在同一 PR；
- 断链、缺失锚点、错误码缺页阻断 `verify`；
- 语言：代码/注释英文；设计文档可中文优先 + 英文摘要；用户指南英文优先，中文版可滞后但必须标注。

### 6.11 安全规范

| 威胁 | 规则 | 检查 |
| --- | --- | --- |
| 供应链 | 只从 Central/固定镜像取依赖；版本固定；发布签名；可复现 | 构建脚本、发布清单 |
| 运行期下载 | 库自身不下载；只允许 Paper 在启用前解析 | `ARCH-Z16` |
| 服务端内部反射 | 禁止 NMS/CraftBukkit；禁止 `setAccessible` 进 JDK 内部 | `ARCH-Z09` |
| 消息注入 | `Arg` 默认转义 MiniMessage；只有显式 `parsed` 才解析 | 单元测试 |
| 配置/数据路径 | 表名/文件名白名单；拒绝 `..`、绝对路径、符号链接逃逸 | 单元测试 |
| YAML 反序列化 | 只用安全加载器；禁止任意对象类型/自定义标签 | 代码评审 + 测试 |
| JSON | 不做多态类型信息；限制嵌套深度与文件大小 | 单元测试 |
| 权限 | 有权限节点的命令默认拒绝；控制台显式区分；不缓存跨会话权限 | 命令测试 |
| 物品安全 | PDC 不作为授权依据；GUI 默认取消点击；关闭时清理 | UI 测试 |
| 日志泄露 | 不记录密码/token/聊天/IP；错误消息脱敏 | 评审 |
| 拒绝服务 | 输入长度、分页大小、文件大小、任务频率有上限 | 单元测试 |

### 6.12 性能预算

| 指标 | 预算 | 测量 |
| --- | --- | --- |
| 启动（100 组件/20 命令/10 表） | < 100 ms | 基准测试，CI 记录 |
| 主线程单次阻塞 | < 5 ms | 代码评审 + 基准 |
| 命令分发（不含业务） | < 1 ms | 微基准 |
| JAR 体积 | ≤ 1 MB | `mvn package` 断言 |
| 配置重载（1 MB YAML） | < 50 ms | 基准 |
| JSON 查询（10 万行，索引命中） | < 10 ms | 基准 |
| 每玩家 UI 会话内存 | 有界；关闭即释放 | 泄漏测试 |

**性能规则：**

- 禁止在 `DISCOVER`/`VALIDATE` 加载全 classpath；只读插件 JAR 条目；
- 禁止在主线程做文件 I/O（配置首读与关闭 flush 例外，且有上限）；
- 热路径不做字符串拼接日志（先判断级别）；
- 不为每次调用创建新线程/定时器；
- 基准回归 > 20% 需要解释或修复，不允许静默接受。

### 6.13 度量与复盘

| 指标 | 目标 | 来源 |
| --- | --- | --- |
| 规则违规 | 0 | 结构报告 |
| 跨切片 `.internal` 依赖 | 0 | ArchUnit |
| 切片环 | 0 | ArchUnit |
| kernel 平台导入 | 0 | 编译期 |
| 静态可变字段 | 0 | 源码扫描 |
| 运行时第三方依赖 | 0 | 发布 POM |
| public 类型 | ≤ 60（1.0） | API 索引 |
| 无索引 public 类型 | 0 | API 索引 |
| 文件 > 600 行 | 0 | 结构报告 |
| 覆盖率 | ≥ 70% | JaCoCo |
| JAR 体积 | ≤ 1 MB | 构建断言 |
| 启动 | < 100 ms | 基准 |
| 债务行 | ≤ 10，且无过期 | 债务台账 |

**节奏：**

- 每个 PR：结构报告摘要 + 规则结果；
- 每个 release：预算对比、API diff、迁移/弃用一致性；
- 每季度：切片 owner、债务清理、公共面、性能趋势；
- 每个 major：重新评估层模型、模块拓扑、平台范围。

### 6.14 规范到门禁的映射

| 规范 | 落点 |
| --- | --- |
| 层/切片/包可见性 | `ARCH-Z01`–`Z04`、`Z12` |
| 平台类型与静态调用 | `ARCH-Z05`、`Z09` |
| 静态状态/类加载/重定位 | `ARCH-Z06`、`Z10` |
| 依赖与发布 POM | `ARCH-Z11`、Enforcer、POM 断言 |
| API 状态/索引/兼容 | `ARCH-Z07`、`Z08`、`GOV-Z02`、japicmp |
| 大小与性能 | `ARCH-Z13`、基准测试 |
| 注册与生命周期 | `ARCH-Z14`、双副本测试 |
| 测试车道 | `ARCH-Z15`、CI |
| 错误码/文档 | `GOV-Z03`、docs-build |
| Git/PR/发布 | `GOV-Z04`、PR 模板、发布清单 |
| 安全 | `ARCH-Z09`、`Z16`、注入/路径测试 |
| 例外/债务 | ADR + 债务台账 + 到期检查 |

---

---

## 7. 风险与反模式

### 7.1 风险登记

| ID | 风险 | 早期信号 | 对策 | owner |
| --- | --- | --- | --- | --- |
| `R-01` | 层侵蚀：交付压力下把平台代码塞进 `game`/`kernel` | PR 中出现反向 import、`Bukkit.*` 出现在 `game`、`utils` 包复活 | 模块依赖编译期阻断、ArchUnit、零基线、ADR | architecture owner |
| `R-02` | 过度抽象：为每个 Bukkit 类造端口 | 接口数 > 实现数、7 个端口上限被突破、测试替身膨胀 | 端口上限 + 新端口需 ADR；优先「集中到 platform」 | architecture owner |
| `R-03` | 模块开销：4 个模块拖慢构建、javadoc 聚合复杂 | 构建 > 5 分钟、模块间资源重复、版本联动错误 | 先测量；只在收益明确时保留拆分；降级为单模块需 ADR 并接受门禁弱化 | maintainer |
| `R-04` | 重定位破坏：字符串类名、相对资源、`ServiceLoader` | 重定位 IT 失败、`ClassNotFoundException`、catalog 丢失 | `ARCH-Z10` + 重定位 IT + 资源常量审查 | architecture owner |
| `R-05` | 自动下载失败：离线、镜像不可用、首次启动超时 | 插件加载失败、`libraries/` 缓存不命中、运维求助 | 公开插件默认推荐 shade；文档给离线预案；夜间 IT 覆盖 libraries 模式 | release owner |
| `R-06` | 命令与 `/reload`：重复注册、旧命令仍可执行 | 重载后命令重复/失效、Paper 命令树异常 | `close()` 置 inert；命令集变更要求重启；文档显著说明 | command owner |
| `R-07` | Paper API 演进：Dialog/DataComponent 变化 | 升级 Paper 后编译失败、运行期 `NoSuchMethodError` | 单一基线；版本敏感代码集中在 `platform`；升级 PR 清单；不反射兜底 | platform owner |
| `R-08` | JSON 规模与损坏：启动慢、文件损坏、数据丢失 | 启动 > 预算、`.corrupt-*` 文件、用户投诉回档 | 容量边界、原子写、备份、JDBC v1.1、关闭 flush | data owner |
| `R-09` | 范围漂移：Zero 长成「小 UltiTools」 | 新切片/模块/云相关 PR、public 类型预算突破、领域服务请求 | 非目标清单、类型预算、切片数上限、ADR | maintainer |
| `R-10` | 治理疲劳：规则太多、手工检查、绕道 | 例外数量上升、规则被静默删除、PR 清单形式化 | 20 条规则上限、全自动、季度复盘、规则即代码 | maintainer |
| `R-11` | 性能回归：启动扫描、JSON、主线程阻塞 | 基准超预算、TPS 下降、命令卡顿 | 预算 + 基准 + CI 阈值；热路径评审 | slice owner |
| `R-12` | 品牌混淆：用户以为 Zero 是插件或必须配 UltiTools | 「Zero 怎么没有 `/zero` 命令」、误加 `depend` | 文档首屏澄清、无 `plugin.yml`、独立包名、快速开始对比 | release owner |
| `R-13` | 传递依赖混入：paper-api 的库被误打进发布 JAR | 发布 JAR 出现 `net/kyori`/`com/google`；POM 有依赖 | POM 断言 + JAR 扫描 + Enforcer | release owner |
| `R-14` | 测试与真实服务器差距：MockBukkit 全绿、Paper 失败 | IT 夜间失败、命令/UI 在真实服不工作 | 契约测试 + distribution IT + 每次 PR 的真实服务器冒烟 | slice owner |
| `R-15` | 双副本 / `join-classpath` 串扰 | 两个插件同时装 Zero 后行为异常、静态缓存串数据 | 无静态状态 + 双副本测试 + 公开文档警告 | runtime owner |

### 7.2 反模式清单

以下形态一旦出现，按规则违规处理，不接受「先这样、以后再改」：

- `ZeroUtils`、`CommandHelper`、`DataManager` 这类万能入口；
- `Zero.INSTANCE` / `getInstance()` / 静态 `Map<UUID, …>`；
- 把 `internal` 标成 `public` 只为了「方便调用」；
- 为每个 Bukkit 类造接口，或为「未来换平台」包装 `Player`；
- 事件总线替代直接监听器；`catch (Throwable)` 后继续执行；
- 在 `game` 层 `import org.bukkit.Bukkit`；
- 用反射猜 Paper 版本，而不是在 `platform` 写明确适配；
- 配置 DSL 化（条件、循环、脚本）；
- 在 UI 点击回调里直接改库存且不刷新/关闭；
- 「临时双包」长期存在，没有删除日期；
- 为通过 japicmp 加整包 exclusion；
- 发布 POM 保留 parent 或依赖，靠 shade 后处理「碰巧能跑」；
- 文档写「支持 1.8–最新」而没有测试矩阵；
- 用 `@Disabled` 永久掩盖 flaky 测试。

---

## 8. 里程碑与验收

### 8.1 里程碑

| 阶段 | 范围 | 退出标准 |
| --- | --- | --- |
| `M0` 治理与骨架 | 本文、ADR-0001…0005、4 模块骨架、CI、Spotless、ArchUnit 空规则、发布 POM 断言 | `mvn verify` 全绿；空项目也跑全部门禁；规则 0 违规；文档头部齐全 |
| `M1` 行走骨架 | kernel runtime（容器/生命周期/台账/诊断）、`Zero`/`ZeroPlugin`、扫描器、示例插件、1 条命令、1 个配置、1 条消息 | 示例插件在 Paper 26.3 以 shade 模式启动；kernel lane 无 Paper；启动报告可读；双副本测试通过 |
| `M2` 命令/配置/文本 | 参数类型表、补全、冷却、异步、usage、错误码；配置约束/reload/注释保留；catalog/locale/注入防护 | 示例插件覆盖 UltiTools demo 的命令/配置/消息行为；真实服务器 IT 通过；错误码目录完整 |
| `M3` 物品/数据 | `ItemSpec`/PDC/`Items`；JSON 存储、索引、查询、事务、原子写、损坏恢复、flush | 10 万行查询 < 10 ms；损坏恢复测试通过；关服 flush 无丢行；事务回滚测试通过 |
| `M4` UI/调度/事件 | 箱子菜单、Dialog、会话、玩家退出清理；`@Scheduled`；监听器扫描；关闭顺序 | UI 会话无泄漏；玩家退出/插件关闭清理；调度任务全部取消；点击默认取消 |
| `M5` 加固与 0.1.0 | 重定位 IT、`libraries` 夜间 IT、基准、文档、发布清单、0.1.0 | 两种接入方式通过；重定位通过；JAR ≤ 1 MB；0 依赖；规则 0 违规；发布清单全绿 |

**时间不写进退出标准。** 阶段可以并行（例如文档与 M1 骨架），但退出标准不降级；任何阶段不允许以「先发布再补测试」
跳过门禁。

### 8.2 1.0 准入

1.0.0 不是「功能齐全」，而是「承诺稳定」：

- 至少两个 minor（0.1 → 0.2 → 0.3）公开存在，期间无未解决 breaking；
- 公共类型 ≤ 60，全部有索引、状态、`@since`、javadoc；
- 三个真实插件（至少一个外部作者）在 shade 与 `libraries` 模式下使用；
- 迁移表、弃用台账、错误目录、快速开始与 cookbook 完整；
- 重定位、双副本、真实服务器、离线场景测试全部通过；
- 性能预算连续两个 release 达标；
- 债务台账为空或全部在期内且有 owner。

### 8.3 验收矩阵

| 验收项 | 方法 | 通过标准 |
| --- | --- | --- |
| Shade 模式 | 示例插件 shade + relocate，Paper 启动 | 命令/配置/消息/数据/UI 冒烟全过；无类冲突 |
| `libraries` 模式 | 示例插件 `plugin.yml` 一行，独立缓存目录，Paper 启动 | 首次下载成功；二次启动离线可用（缓存命中）；失败信息可读 |
| `paper-plugin.yml` loader | 示例插件 loader 类 + 描述符 | 启动成功；不依赖 `plugin.yml` |
| 重定位 | relocate 到随机包，跑全部冒烟 | 无 `ClassNotFound`、无 catalog 丢失、无字符串失效 |
| 双副本 | 两个 classloader、两个 `Zero` | 静态无串扰；配置/命令/数据隔离；关闭互不影响 |
| 零依赖 | `mvn dependency:tree` + 发布 POM + JAR 扫描 | 无第三方运行时依赖；JAR 无第三方类 |
| 声明诊断 | 错误声明语料库 | 每个错误有码、有定位、启用前失败 |
| 性能 | 基准测试 | 启动 < 100 ms；命令 < 1 ms；JSON 查询 < 10 ms |
| 关闭 | 关服/禁用/玩家退出 | 无任务泄漏、无会话泄漏、数据 flush 完成 |
| 规则 | `mvn verify` | 0 违规、0 例外过期 |

### 8.4 示例插件验收

以附录 B 的迁移示例为基准：

- UltiTools 版本的五类文件合计约 160 行；
- Zero 版本目标 ≤ 90 行（约 45% 下降），且不包含框架内部代码；
- 行为差异只允许「模块宿主 → 普通插件」与「注解改名」，不允许功能退化；
- 迁移后的插件必须能通过同一组行为测试（命令输出、配置读取、数据写入）。

### 8.5 Definition of Done

一个功能只有同时满足以下条件才算完成：

- [ ] 代码在正确的层/切片，规则全绿；
- [ ] 公共 API 有索引、状态、`@since`、javadoc（线程/错误/生命周期）；
- [ ] 单元测试 + 至少一个集成测试（按切片）；
- [ ] 错误码、文档、changelog 更新；
- [ ] 性能预算无回归；
- [ ] 无新增债务；有债务则 ADR + 到期日；
- [ ] 示例插件或 cookbook 有可运行片段。

---

## 9. 开放问题

以下问题不阻塞本文成立，但必须在对应里程碑前由 owner 拍板。每项给出**本文默认**，避免实现期反复。

| ID | 问题 | 本文默认 | 备选 | 决策人 |
| --- | --- | --- | --- | --- |
| `Q-01` | Paper/Java 基线 | Paper 26.3 / Java 25（与 UltiTools 一致，一套基线） | Java 21 / Paper 1.21.8（更广兼容，需放弃或适配 Dialog） | maintainer |
| `Q-02` | JDBC 后端时点 | v1.1 | v1.0 同时提供 SQLite/MySQL | data owner |
| `Q-03` | Dialog 时点 | v1.0（基线含 Dialog） | 若 Q-01 降级，Dialog 推迟或加反射适配 | ui owner |
| `Q-04` | Testkit | v1.1 评估 | 0.x 提供最小测试夹具 | maintainer |
| `Q-05` | 是否发布中间模块 | 否，只发 `UltiKits-Zero` | 发布 kernel/game/platform 供高级用户 | release owner |
| `Q-06` | 坐标大小写 | `UltiKits-Zero`（家族一致） | `ultikits-zero`（Maven 惯例） | release owner |
| `Q-07` | 文档站点 | 新仓库 `docs/` + README；暂不建站 | 独立站点 | docs owner |
| `Q-08` | Folia | 不支持；Scheduler 面不暴露 Bukkit task id | 增加 REGION/ENTITY 适配 | runtime owner |
| `Q-09` | 是否并入父 reactor | 否，独立仓库 | 作为父 reactor 的子模块 | maintainer |
| `Q-10` | public 类型预算 | 1.0 时 ≤ 60 | 按切片分配更细预算 | API owner |
| `Q-11` | `libraries` 支持级别 | 一等接入方式，发布说明标注实现依赖 | 仅实验性支持，默认推荐 shade | release owner |
| `Q-12` | 命令注册后端 | v1 `CommandMap` | v1.1 增加 Brigadier 适配器 | command owner |
| `Q-13` | 动态 Bean 查找 | v1 不提供；全部构造器注入 | v1.1 `BeanProvider` | runtime owner |
| `Q-14` | 名称/商标核查 | 已完成 Maven Central/Modrinth/Hangar 初步核查（附录 D） | 发布前做正式商标与域名核查 | maintainer |

---

## 附录 A：证据索引

所有数字与事实均为 **2026-12-08** 快照。仓库事实来自当前工作树（`feature/architecture-ports`），Paper 事实来自
本地 `~/.m2` 的 `paper-api-26.3.build.258-stable-sources.jar` 与 PaperMC 文档。

| ID | 事实 | 证据 | 复核方式 |
| --- | --- | --- | --- |
| `A-01` | 本文档位于 `docs/` 下且被 git 忽略 | `.gitignore:129` 的 `docs/*` | `git check-ignore -v docs/ultikits-zero-design.md` |
| `A-02` | `plugin.yml` 的 `libraries` 是 GAV 列表，从 Maven Central 解析并加入 classpath | Paper 文档 `src/content/docs/paper/dev/getting-started/plugin-yml.mdx`；`PluginDescriptionFile#getLibraries`（paper-api 26.3 sources，约 1045–1057 行） | 解压 sources JAR，检索 `getLibraries` |
| `A-03` | Paper 用 `LibraryLoader` 解析并缓存到 `libraries/`，默认使用 Maven Central 镜像 | `org/bukkit/plugin/java/LibraryLoader.java`（26.3 sources）；`MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR` | 解压 sources JAR，检索 `LibraryLoader` / `MAVEN_CENTRAL_DEFAULT_MIRROR` |
| `A-04` | 插件 classloader 的查找顺序：父/自身 JAR → library loader → classloader group | `PluginClassLoader#loadClass0`（26.3 sources，约 183–215 行） | 解压 sources JAR，检索 `checkLibraries` |
| `A-05` | `paper-plugin.yml` 用 `loader`/`bootstrapper`，没有 `libraries` 字段 | Paper 文档 `paper-plugins.md`；本仓库 `paper-plugin.yml` 与其契约测试 `RuntimeLibraryContractTest` | 阅读 Paper 文档；`grep libraries paper-plugin.yml` |
| `A-06` | `MavenLibraryResolver` 的默认镜像常量与推荐用法 | `io/papermc/paper/plugin/loader/library/impl/MavenLibraryResolver.java`（26.3 sources） | 解压 sources JAR，检索 `MAVEN_CENTRAL_DEFAULT_MIRROR` |
| `A-07` | `CommandMap#getKnownCommands` 是 Paper 暴露的 API，可用于移除命令 | `org/bukkit/command/CommandMap.java`（`// Paper start - Expose Known Commands`）；`SimpleCommandMap#getKnownCommands` | 解压 sources JAR，检索 `Expose Known Commands` |
| `A-08` | Paper 提供的库包括 Adventure 5.2、Gson 2.14、SnakeYAML 2.2 | `paper-api-26.3.build.258-stable.pom` | 检查该 POM 的 dependency 列表 |
| `A-09` | UltiTools 主源码 104,528 行 / 560 文件；kernel 10,782 行 / 47 文件 | 当前工作树 | 见下方「规模复核命令」 |
| `A-10` | UltiTools public 类型声明 452；规模与结构问题见治理文档 | `ARCHITECTURE-GOVERNANCE.md` §2、§5.7 | 阅读该文档；按附录 A.2 复算 |
| `A-11` | 父项目五层十一刀片、规则目录、基线机制 | `ARCHITECTURE-GOVERNANCE.md` §3、§5 | 阅读 §3.1–3.8、§5.1 |
| `A-12` | 设计文档语言规则：中文优先 + 英文标题/摘要 | `docs/README.md`「Single-source rules」 | 阅读该节 |
| `A-13` | 父项目基线为 Java 25 / Paper 26.3 | 根 `pom.xml` 的 `java.version`/`paper-api`；`paper-plugin.yml` | 阅读根 POM 与描述符 |
| `A-14` | 名称初步核查：`UltiKits-Zero` 在 Maven Central/Modrinth/Hangar 无精确命中 | Central `a:"UltiKits-Zero"` → 0；Modrinth `query=ultikits zero` → 0；Hangar `q=UltiKits Zero` → 0 | 查询日期 2026-12-08；见附录 D |
| `A-15` | UltiTools 的便捷/声明面清单 | `README.md` 能力表、`DECLARATIVE-API.md` §2、`CONVENIENCE-API.md` §2 | 阅读对应章节 |

**规模复核命令：**

```bash
find ultitools-api/src/main/java -name '*.java' | xargs wc -l | tail -1
find ultitools-kernel/src/main/java -name '*.java' | xargs wc -l | tail -1
find ultitools-api/src/main/java -name '*.java' | wc -l
find ultitools-kernel/src/main/java -name '*.java' | wc -l
```

**Paper 源码复核命令（示例）：**

```bash
unzip -p ~/.m2/repository/io/papermc/paper/paper-api/26.3.build.258-stable/paper-api-26.3.build.258-stable-sources.jar \
  org/bukkit/plugin/PluginDescriptionFile.java | grep -n 'getLibraries'
unzip -p ~/.m2/repository/io/papermc/paper/paper-api/26.3.build.258-stable/paper-api-26.3.build.258-stable-sources.jar \
  org/bukkit/plugin/java/PluginClassLoader.java | grep -n 'checkLibraries'
```

---

## 附录 B：从 UltiTools 迁移示例

以下示例取自本仓库 demo module 的结构，简化为「命令 + 配置 + 表 + 服务 + 监听器」五件套。

### B.1 迁移前（UltiTools 模块）

```java
@UltiToolsModule(scanBasePackages = "com.example.demo")
public final class DemoModule extends UltiToolsPlugin {
    @Override public boolean registerSelf() { return true; }
}

@CmdExecutor(alias = "demo", description = "Demo command")
public final class DemoCommand extends BaseCommandExecutor {
    @Autowired private DemoService service;

    @CmdMapping(format = "hello <name>")
    public void hello(@CmdSender Player player, @CmdParam("name") String name) {
        service.hello(player, name);
    }
}

@ConfigEntity("config/demo.yml")
public final class DemoConfig extends AbstractConfigEntity {
    @ConfigEntry(path = "greeting") private String greeting = "Hello";
    public DemoConfig(String path) { super(path); }
}

@Table("demo_greetings")
public final class Greeting extends BaseDataEntity<String> {
    @Column("name") private String name;
}

@Service
public final class DemoService implements DemoActions {
    @Autowired private DemoModule module;
    @Autowired private Messages messages;

    @Override public void hello(Player player, String name) {
        module.getDataOperator(Greeting.class).insert(new Greeting(name));
        messages.send(player, messages.key("demo.hello"), Arg.string("name", name));
    }

    @Scheduled(delay = 5, period = 10)
    public void heartbeat() { /* ... */ }
}

@EventListener
public final class JoinListener implements Listener {
    @Autowired private DemoActions actions;
    @EventHandler public void onJoin(PlayerJoinEvent event) { /* ... */ }
}
```

### B.2 迁移后（Zero 库）

```java
public final class DemoPlugin extends JavaPlugin {
    private Zero zero;

    @Override public void onEnable() {
        zero = Zero.builder(this)
                .scan("com.example.demo")
                .enable();
    }

    @Override public void onDisable() {
        if (zero != null) zero.close();
    }
}

@Command(name = "demo", description = "Demo command")
public final class DemoCommand {
    @Autowired private DemoService service;

    @Subcommand("hello <name>")
    public void hello(@Sender Player player, @Arg("name") String name) {
        service.hello(player, name);
    }
}

@ConfigFile("config/demo.yml")
public final class DemoConfig extends ConfigModel {
    @Entry(path = "greeting") private String greeting = "Hello";
}

@Table("demo_greetings")
public final class Greeting extends Entity<String> {
    @Column("name") private String name;
}

@Service
public final class DemoService implements DemoActions {
    @Autowired private Zero zero;
    @Autowired private DemoConfig config;
    @Autowired private Messages messages;

    @Override public void hello(Player player, String name) {
        zero.data(Greeting.class).insert(new Greeting(name));
        messages.send(player, messages.key("demo.hello"), Arg.string("name", name));
    }

    @Scheduled(delay = 5, period = 10)
    public void heartbeat() { /* ... */ }
}

@Component
public final class JoinListener implements Listener {
    @Autowired private DemoActions actions;
    @EventHandler public void onJoin(PlayerJoinEvent event) { /* ... */ }
}
```

### B.3 对照

| 维度 | 迁移前 | 迁移后 |
| --- | --- | --- |
| 宿主 | `UltiToolsPlugin` 模块 | 普通 `JavaPlugin` |
| 入口 | 模块加载器 | `Zero.builder(this).enable()` |
| 命令类 | 继承 `BaseCommandExecutor` | 普通类 |
| 命令注解 | `@CmdExecutor`/`@CmdMapping`/`@CmdParam` | `@Command`/`@Subcommand`/`@Arg` |
| 配置 | `AbstractConfigEntity` + `@ConfigEntity` | `ConfigModel` + `@ConfigFile` |
| 实体 | `BaseDataEntity<String>` | `Entity<String>` |
| 数据访问 | `module.getDataOperator(...)` | `zero.data(...)` |
| 事件 | `@EventListener` | `@Component` + `Listener` |
| 依赖 | `depend: [UltiTools]` | 无 |
| 模块/云/管理命令 | 可用 | 不适用 |

**目标：** 五类文件从约 160 行降到 ≤ 90 行，行为测试不变；差异仅限宿主与注解命名。

---

## 附录 C：术语表

| 术语 | 含义 |
| --- | --- |
| **层（layer）** | 依赖方向与可见性单位；Zero 为 `kernel`/`game`/`platform`/`bootstrap` 四层 |
| **切片（slice）** | 变更所有权单位；Zero 为 `runtime`/`command`/`config`/`text`/`item`/`data`/`ui`/`entry` |
| **契约包** | 切片对外可见的包（根包 + `.spi`）；必须有 `package-info.java` |
| **internal 包** | 实现包；只有同层或 `bootstrap` 可导入 |
| **端口（port）** | 需要替换或测试替身的行为接口；Zero 限定 7 个 |
| **适配器（adapter）** | 端口在 `platform` 的实现；唯一允许调用平台机制的地方 |
| **组合根（composition root）** | 唯一知道「用哪个适配器、按什么顺序装配」的层；Zero 为 `bootstrap` |
| **受控平台类型** | 允许出现在公开签名中的 Bukkit/Paper/Adventure 类型，见 §3.7 |
| **注册台账（RegistrationLedger）** | 记录每个激活效果及其逆操作的实例级账本；关闭时逆序执行 |
| **声明（declaration）** | 作者写的注解/字段/方法意图；框架在 `DISCOVER`/`VALIDATE` 转成 spec |
| **激活（activation）** | 把 spec 变成运行时注册、实例、文件、任务、会话的阶段 |
| **亲和（affinity）** | 方法要求的执行线程类别：`GLOBAL`/`ASYNC`/`CALLER` |
| **catalog** | 按 locale 组织的消息文件集合；缺失 key 不抛异常 |
| **viewer** | 接收渲染结果的 `Audience`（玩家、控制台、转发受众） |
| **零基线（zero baseline）** | 不记录「当前违规数」；任何违规直接失败，例外走 ADR + 债务 |
| **债务行（debt row）** | 有 owner、到期版本、退出条件的例外记录；过期即构建失败 |
| **API 索引** | 记录每个 public 类型的状态、`@since`、受众、平台类型的生成文件 |
| **japicmp** | 二进制兼容比较工具；Zero 自 1.0 起阻断不兼容变更 |
| **转发壳（forwarding shell）** | 旧类型委托新类型的兼容层；用于 stable 类型的大版本迁移 |

---

## 附录 D：名称备选与放弃理由

用户在 2026-12-08 决定使用 **UltiKits Zero**。下表记录此前候选，避免未来重复讨论；不是待定方案。

| 名称 | 优点 | 放弃理由 | 核查 |
| --- | --- | --- | --- |
| **UltiLite** | 家族感强，「Lite」直观 | 「Lite」暗示 UltiTools 的子集，容易被理解为「必须配 UltiTools」；与「零依赖/零全局状态」的定位不如 Zero | Central `a:ultilite` 0；Modrinth 0 |
| **UltiKit** | 短，像工具箱 | 没有「零」的工程承诺；容易被当成另一个通用工具集 | Central `a:ultikit` 0；Modrinth 0 |
| **UltiBase** | 像基础库 | 听起来是「被继承的基类」或底层依赖，不适合作为完整库名 | Modrinth 0；Central 未复核 |
| **LiteTools** | 描述性强 | 过于通用，容易与 `Tools` 类项目混淆；没有家族信号 | Central artifact 名可用 |
| **Toolbelt** | 隐喻好，工具带 | Modrinth 已有多个同名 mod；Central 已有 `toolbelt` artifact | 冲突，不推荐 |
| **Scaffold** | 脚手架，贴合「减少样板」 | Modrinth 已有同名 mod；语义偏「临时结构」，不适合长期库名 | 冲突，不推荐 |
| **PaperKit** | 直白 | Paper 商标/官方关联风险；不适合第三方库 | 未采用 |
| **UltiTools-Lite** | 最直白 | 暗示必须与 UltiTools 配套，直接违背「无需搭配」的定位 | 未采用 |

**最终坐标核查（2026-12-08）：**

- Maven Central：`a:"UltiKits-Zero"` → `numFound: 0`；
- Modrinth：`query=ultikits zero` → `total_hits: 0`；
- Hangar：`q=UltiKits Zero` → `count: 0`。

核查只覆盖公开索引，不构成商标/域名法律意见；正式发布前仍应做一次商标与域名核查（`Q-14`）。

---

## 结语

UltiKits Zero 的价值不在于「把 UltiTools 改小」，而在于把「减少样板代码」从**一个服务端框架的附属能力**
变成**一个插件可以随身携带的库**，并把这种轻量建立在可执行的分层、切片与规范上。

本文的三条底线：

1. **层不能反向。** 反向依赖不是风格问题，而是库无法独立演进的根因；
2. **切片不能串。** 跨切片只走契约包，internal 不是「内部 API」，而是「不属于承诺」；
3. **规范不能只写在文档里。** 每条规则都要有检查、有 owner、有到期日；没有落点的规范不写。

如果未来某个需求要求突破这三条，正确的动作是写 ADR、改模型、付出兼容成本，而不是在 PR 里加一个例外。
Zero 的「零」不是「零规则」，而是「零借口」。

