# UltiKits Zero

[![CI](https://github.com/UltiKits/Zero/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/UltiKits/Zero/actions/workflows/ci.yml)

严格分层、零依赖的 Paper 与 Folia 插件库：类型化命令、配置、消息、物品、数据、UI、调度与诊断，
没有插件宿主、没有模块加载器、没有云连接。

> **状态：`0.5.0`（多平台架构发布）。** 十个模块、三个发布物与显式 `Platform` SPI：同一份代码可运行在
> Paper 与 Folia 上，平台专用产物只包含自己的适配器。容器、类型化命令、YAML 配置、消息、富物品、
> 异步 JSON 数据存储、UI 菜单与 Dialog 均已实现并通过测试。公共面仍为实验版本，1.0 前可能调整。

> 英文版 [README.md](README.md) 为准；中文版可能滞后，但必须标注。

## 为什么还需要另一个库

一个小 Paper 插件总在重复同样的样板：解析子命令、绑定配置、给消息上色、映射一张表、拼一个菜单。
UltiTools 已经解决了这些问题，但代价是让插件依赖一个**服务端框架**：一个装在服务器上的插件、一套模块系统、
一个云连接和五个第三方运行时库。

UltiKits Zero 只取其中「日常 20%」，把它做成普通库：消费者声明一个坐标，在 `onEnable` 里构造一个
`Zero` 实例；没有 `depend`、没有 `connect()`、没有全局单例、没有网络生命周期。

## 五个零

| 承诺 | 含义 | 检查方式 |
| --- | --- | --- |
| **零声明运行时依赖** | 发布 POM 不声明第三方运行时依赖；Adventure、Gson、SnakeYAML 由 Paper 提供 | Enforcer、`DependencyPolicyTest`、`PublishArtifactIT` |
| **零全局状态** | 没有 `Zero.getInstance()`、没有静态注册表；每个插件持有自己的 `Zero` | `SourceRulesTest`、`ArchitectureRuleSelfTest` |
| **零配套插件** | 普通 JAR：没有 `plugin.yml`，不要求 UltiTools、Vault、PlaceholderAPI | JAR 扫描、CI |
| **零运行期下载** | 库自身从不下载；只允许 Paper 的 library loader 在启用前解析 | `SourceRulesTest`、`ARCH-Z16` |
| **零静默失败** | 声明错误在启用前聚合；运行期错误带 `ZERO-*` 码 | 错误码目录门禁、`GOV-Z03` |

## 0.5.0 交付

- **十个 Maven 模块、三个发布物。** `kernel`（classpath 上没有 Paper）、`api`（插件作者契约与端口）、
  `data`（平台无关 JSON 存储）、`bukkit`（共享 Bukkit 适配）、`paper`（Dialog 与 Paper 入口）、
  `folia`（区域化调度）、`bootstrap`（入口与组合根），以及 `distributions/` 下的三个发布物：
  `UltiKits-Zero`（通用）、`UltiKits-Zero-Paper`、`UltiKits-Zero-Folia`。
- **编译期强制层方向。** `kernel` 没有 `paper-api`；`api` 不依赖平台实现；`data` 不依赖 Bukkit；
  `bootstrap` 不依赖任何实现模块；Enforcer 禁止反向依赖，`ARCH-Z22` 证明组合根保持抽象。
- **显式平台注入。** `Zero.builder(plugin, platform)` 与 `ZeroPlugin.platform()`；Paper/Folia/通用入口
  分别是 `PaperPlatform`、`FoliaPlatform`、`UniversalPlatform.create(plugin)`。组合根从不猜测或反射。
- **Paper + Folia。** `bukkit` 承载共享适配，`paper` 增加 Dialog API，`folia` 只替换调度与全局线程判定。
- **可执行门禁。** ArchUnit 层/切片规则、源码禁用 API 与包名扫描、POM scope 策略、flatten POM 与
  shaded JAR 断言、错误码与债务台账检查。
- **可用的数据切片。** `Zero.data(Class)` 支持 `Entity<String>`/`Entity<Long>`、异步单写者 JSON
  存储、索引、排序、分页、事务与关闭 flush。
- **Paper Dialog 与本地化物品。** `Notice`/`Confirm`/`Form` 使用 Paper Dialog；物品支持受控数据组件
  白名单与插件命名空间 marker；Folia 复用同一套适配器。
- **日常 20% 的 API 补齐。** 查询操作符与仓储批量方法、`Items` 物品栈编解码、可感知点击的菜单与
  原地刷新、类型化对话框输入、逐接收者消息渲染与可注入的 locale 解析器；公共类型 72/100（ADR-0010）。
- **被推迟缺口的关闭（`0.4.0`）。** 命令并发准入（`@UsageLimit`）与配置绑定冷却、自定义配置转换器与
  `ConfigModel.save()`、`Query.limit/offset` 与 `Op.LIKE`、无闪烁翻页的 `PagedMenu`、`Button.refresh`、
  `Menu.Builder.fill`、`Form.onCancel`、UI 会话查询、带退出清理的 `@PlayerCache`，以及返回
  `ReloadReport` 的 `Zero.reload()`。
- **剩余开发体验缺口。** 逐接收者标题（`Messages.sendTitle`）、目录键查询（`Messages.has`）、配置
  重载钩子（`ConfigModel.onReload`）、配置绑定调度（`@Scheduled(periodKey)` +
  `ZeroBuilder.scheduleTicks`）、原始物品数据组件（`ItemSpec.Builder.data`）、按行列摆放的菜单按钮与
  边框、表单文本初值，以及带返回值的事务（`DataStore.transactionReturning`）。
- **声明与生命周期收尾。** 发送者参数类型直接表达玩家/控制台目标（`Player`、`ConsoleCommandSender`、
  `CommandSender`），`@Sender` 可省略；帮助与补全过滤当前发送者不可达的路由；同步命令异常记录
  `ZERO-1106` 并回执发送者。
- **开发体验收尾。** `Text.of(key, args...)` 把参数带入物品快照；配置聚合全部字段错误并支持类型化
  `List`/`Set`；事务可以首次打开新表；菜单支持一次性的 `onClose`；`ItemSpec.toBuilder` 派生修改；
  `ZeroPlugin` 回调失败不会泄漏运行中的实例。
- **门禁自测。** 每条架构/源码规则都有违规夹具证明其确实会触发，空仓库无法让门禁「空转通过」。
- **CI 与评审模板。** JDK 25 上 `./mvnw -B -ntp clean verify`、独立 kernel lane、结构报告、PR 清单与 issue 表单。

## 路线图

| 里程碑 | 范围 |
| --- | --- |
| **M0** | 治理、四模块骨架、门禁、CI —— **完成** |
| M1 | kernel runtime、入口 API、示例插件 —— **完成** |
| M2 | 命令、配置、文本切片 —— **完成** |
| M3 | 物品与 JSON 数据存储 —— **0.1.0 完成，0.2.0 加固** |
| M4 | 箱子 UI、Dialog、调度与事件扫描 —— **0.2.0 完成** |
| M5 | 重定位、`libraries`、基准、文档、`0.1.0` 发布门禁 —— **0.2.0 完成** |
| M6 | 数据/UI 加固、真实服务器与发布门禁、`0.2.0` —— **完成** |
| M7 | API/开发体验收尾与 `0.3.0` 发布 —— **完成** |
| M8 | 推迟缺口关闭、UI/数据易用性与 `0.4.0` 发布 —— **完成** |
| **M9**（当前） | 十模块、三产物、Paper + Folia 与 `0.5.0` 发布 —— **完成** |

## 从源码构建

要求：**JDK 25**；首次构建需要网络下载 Maven wrapper。无需全局 Maven，仓库通过 wrapper 固定 Maven 3.9.11。

```bash
export JAVA_HOME=/path/to/jdk-25          # Windows: set JAVA_HOME=...
./mvnw -B -ntp clean verify               # 全部门禁
./mvnw -B -ntp -pl kernel test
./mvnw -B -ntp -pl distributions/distribution-universal -am package
./mvnw spotless:apply                     # 应用 google-java-format
```

`verify` 会生成 `distributions/distribution-universal/target/structure-report.md` 与
`structure-report.json`。三个 shaded 产物分别位于
`distributions/distribution-universal/target/UltiKits-Zero-0.5.0.jar`、
`distributions/distribution-paper/target/UltiKits-Zero-Paper-0.5.0.jar` 与
`distributions/distribution-folia/target/UltiKits-Zero-Folia-0.5.0.jar`。

构建必须在 JDK 25 上运行：Enforcer 会以明确信息拒绝其他 JVM，因为格式门禁与 Paper 基线是绑定固定的。

## 仓库结构

| 路径 | 用途 |
| --- | --- |
| `kernel` | 与平台无关的契约与机制 |
| `api` | 插件作者契约、端口与 `Platform` 组合 SPI |
| `data` | 平台无关 JSON 数据存储 |
| `bukkit` | 共享 Bukkit API 适配（无 Paper 专有 API） |
| `paper` | Paper Dialog 渲染与 Paper 平台入口 |
| `folia` | Folia 区域化运行时与 Folia 平台入口 |
| `bootstrap` | `Zero`/`ZeroBuilder`/`ZeroPlugin` 与组合根 |
| `distributions/` | 三个发布物、shade/flatten 配置与仓库门禁 |
| `docs/ultikits-zero-design.md` | 种子设计文档（中文，意图的权威来源） |
| `docs/adr/` | 架构决策记录 |
| `docs/architecture/` | owner、规则状态、债务台账 |
| `PROJECT.md` | 仓库不变量与协作流程 |

## 计划中的接入方式（M1 起）

**按服务器选择恰好一个产物，并只能三选一访问方式**；混用会让 classpath 出现二义。

| 产物 | 服务器 | 平台入口 |
| --- | --- | --- |
| `com.ultikits:UltiKits-Zero` | Paper 与 Folia（自动选择） | `UniversalPlatform.create(this)` |
| `com.ultikits:UltiKits-Zero-Paper` | 仅 Paper | `new PaperPlatform(this)` |
| `com.ultikits:UltiKits-Zero-Folia` | 仅 Folia | `new FoliaPlatform(this)` |

Shade 进插件：

```xml
<dependency>
  <groupId>com.ultikits</groupId>
  <artifactId>UltiKits-Zero</artifactId>
  <version>0.5.0</version>
</dependency>
```

由 Paper 在 `onEnable` 前解析：

```yaml
name: MyPlugin
main: com.example.myplugin.MyPlugin
version: '1.0.0'
api-version: '1.21'
libraries:
  - com.ultikits:UltiKits-Zero:0.5.0
```

在 `onEnable` 中注册平台：

```java
public final class MyPlugin extends ZeroPlugin {
    @Override
    protected Platform platform() {
        return UniversalPlatform.create(this);   // 或 new PaperPlatform(this) / new FoliaPlatform(this)
    }

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.myplugin");
    }
}
```

`paper-plugin.yml` 通过 `PluginLoader` 也能做到；见设计文档 §2.4。真实服务器 smoke 脚本为
`scripts/paper-smoke.sh` 与 `scripts/folia-smoke.sh`，未配置对应下载地址时跳过。支持 Paper 26.3、
暴露同一 Paper API 的 Folia 构建、Adventure 5.2.0、Java 25 与 Minecraft API 1.21；Spigot 仍是非目标。

## 治理

- [快速开始](docs/quickstart.md)
- [Cookbook](docs/cookbook.md)
- [从 UltiTools 迁移](docs/migration/ultitools.md)
- [设计文档](docs/ultikits-zero-design.md)
- [PROJECT.md](PROJECT.md)
- [COMPATIBILITY.md](COMPATIBILITY.md)
- [ADR 索引](docs/adr/README.md)
- [规则目录](docs/architecture/rules.md)
- [UltiTools 缺口审计](docs/architecture/ultitools-gap-audit.md)
- [错误码](docs/error-codes/README.md)

## 许可证

MIT © 2026 UltiKits。
