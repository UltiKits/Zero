# UltiKits Zero

[![CI](https://github.com/UltiKits/Zero/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/UltiKits/Zero/actions/workflows/ci.yml)

严格分层、零依赖的 Paper 插件库：类型化命令、配置、消息、物品、数据、UI、调度与诊断，
没有插件宿主、没有模块加载器、没有云连接。

> **状态：M4 进行中（`0.1.0-SNAPSHOT`）。** 容器、生命周期、入口 API、调度、类型化命令、YAML 配置、消息、富物品、
> JSON 数据存储与 UI 菜单/表单已经实现并通过测试；`examples/zero-demo` 中的独立示例插件可以基于已发布产物构建。
> 发布门禁与公共 API 冻结是后续工作；本页内容尚不构成已发布的契约。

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

## M0 交付

- **四个 Maven 模块、一个发布物。** `kernel`（classpath 上没有 Paper）、`game`（插件作者契约）、
  `platform`（唯一允许调用 Bukkit 的层）、`distribution`（组合根，发布为 `com.ultikits:UltiKits-Zero`）。
- **编译期强制层方向。** `kernel` 没有 `paper-api`；`game` 没有 `platform`；`platform` 没有 `bootstrap`；
  Enforcer 禁止反向依赖。
- **可执行门禁。** ArchUnit 层/切片规则、源码禁用 API 与包名扫描、POM scope 策略、flatten POM 与
  shaded JAR 断言、错误码与债务台账检查。
- **门禁自测。** 每条架构/源码规则都有违规夹具证明其确实会触发，空仓库无法让门禁「空转通过」。
- **CI 与评审模板。** JDK 25 上 `./mvnw -B -ntp clean verify`、独立 kernel lane、结构报告、PR 清单与 issue 表单。

## 路线图

| 里程碑 | 范围 |
| --- | --- |
| **M0**（当前） | 治理、四模块骨架、门禁、CI |
| M1 | kernel runtime（容器、生命周期、台账、诊断、扫描器）、`Zero`/`ZeroBuilder`/`ZeroPlugin`、示例插件、第一条命令/配置/消息 —— **完成** |
| M2 | 命令、配置、文本切片 —— **完成** |
| M3 | 物品与 JSON 数据存储 |
| M4 | 箱子 UI、Dialog、调度与事件扫描 |
| M5 | 重定位与 `libraries` IT、基准、文档、`0.1.0` 发布门禁 |

## 从源码构建

要求：**JDK 25**；首次构建需要网络下载 Maven wrapper。无需全局 Maven，仓库通过 wrapper 固定 Maven 3.9.11。

```bash
export JAVA_HOME=/path/to/jdk-25          # Windows: set JAVA_HOME=...
./mvnw -B -ntp clean verify               # 全部门禁
./mvnw -B -ntp -pl ultikits-zero-kernel test
./mvnw -B -ntp -pl ultikits-zero-distribution -am package
./mvnw spotless:apply                     # 应用 google-java-format
```

`verify` 会生成 `ultikits-zero-distribution/target/structure-report.md` 与 `structure-report.json`。
shaded 产物位于 `ultikits-zero-distribution/target/UltiKits-Zero-0.1.0-SNAPSHOT.jar`。

构建必须在 JDK 25 上运行：Enforcer 会以明确信息拒绝其他 JVM，因为格式门禁与 Paper 基线是绑定固定的。

## 仓库结构

| 路径 | 用途 |
| --- | --- |
| `ultikits-zero-kernel` | 与平台无关的契约与机制 |
| `ultikits-zero-game` | 插件作者契约；受控 Paper 类型只出现在签名中 |
| `ultikits-zero-platform` | Paper/文件系统适配；唯一允许调用 Bukkit 的层 |
| `ultikits-zero-distribution` | 组合根、shaded 产物、架构门禁 |
| `docs/ultikits-zero-design.md` | 种子设计文档（中文，意图的权威来源） |
| `docs/adr/` | 架构决策记录 |
| `docs/architecture/` | owner、规则状态、债务台账 |
| `PROJECT.md` | 仓库不变量与协作流程 |

## 计划中的接入方式（M1 起）

**只能三选一**；混用会让 classpath 出现二义。

Shade 进插件：

```xml
<dependency>
  <groupId>com.ultikits</groupId>
  <artifactId>UltiKits-Zero</artifactId>
  <version>0.1.0</version>
</dependency>
```

由 Paper 在 `onEnable` 前解析：

```yaml
name: MyPlugin
main: com.example.myplugin.MyPlugin
version: '1.0.0'
api-version: '26.3'
libraries:
  - com.ultikits:UltiKits-Zero:0.1.0
```

`paper-plugin.yml` 通过 `PluginLoader` 也能做到；见设计文档 §2.4。支持范围只有 Paper 26.3 / Java 25；
Spigot 与 Folia 是明确的非目标。

## 治理

- [设计文档](docs/ultikits-zero-design.md)
- [PROJECT.md](PROJECT.md)
- [COMPATIBILITY.md](COMPATIBILITY.md)
- [ADR 索引](docs/adr/README.md)
- [规则目录](docs/architecture/rules.md)
- [错误码](docs/error-codes/README.md)

## 许可证

MIT © 2026 UltiKits。
