# 快速开始

本教程会带你创建一个 Paper 插件。输入 `/hello Alex` 后，插件会回复 `Hello, Alex!`。你将把 Zero 打进插件 JAR，让它自动发现一条命令，并从文件中加载问候语。安装后可以直接修改这份文件。如果已有插件，也可以保留原来的主类，[显式注册一条命令](/docs/getting-started/progressive-adoption)。

## 1. 添加依赖

请准备 JDK 25、Maven 和一台符合[环境要求](/docs/getting-started/requirements)的测试服务器。本例使用 Paper、`UltiKits-Zero-Paper` 和 Maven Shade。只需将插件 JAR 放入 `plugins/`。Zero 本身没有插件描述文件，也无需在 `depend` 中声明。

### 选择发行包 [#choose-one-distribution]

| 目标平台 | `com.ultikits` 组下的构件 | 主类中要导入的类 |
| --- | --- | --- |
| Paper 和 Folia | `UltiKits-Zero-Paper` | `com.ultikits.zero.platform.paper.ZeroPlugin` |

`UltiKits-Zero-Paper` 是唯一的已发布坐标，同时服务两类服务器。它会在插件启动时选择适配器，因此面向 Folia 时构件和导入语句都保持不变。面向 Folia 的插件还须满足 [Folia 的线程要求](/docs/advanced/folia-and-regions)，之后才能在插件描述文件中声明 `folia-supported: true`。

### 解析依赖 [#resolve-the-dependency]

本文使用 Zero `0.9.0`。如果你正在使用本地检出的源码，或者 Maven 仓库无法解析该版本，请使用 JDK 25 **在 Zero 仓库根目录**运行以下命令，将该发行包安装到本地 Maven 仓库。

```bash
./mvnw -B -ntp install
```

本地安装的依赖可供编译和 Shade 打包使用。Paper 服务端的依赖解析器有独立的缓存和仓库配置，与开发机上的 `~/.m2` 互不影响。

### 从当前源码生成示例 [#generate-the-example-from-this-checkout]

如果已安装 Python 3，请在 Zero 仓库根目录运行 `python3 scripts/quickstart.py`。[脚本](../scripts/quickstart.py)会从本教程的英文原文中提取下文的五个文件，并加入 MIT 许可声明。请将 `target/hello-zero.zip` 解压到**仓库以外的目录**，避免 Maven 在 `clean` 阶段删除你的修改。打开解压后的 `hello-zero/pom.xml`，直接跳到[构建与验证](#build-and-verify)。也可以按下文手动创建相同的文件。

### 使用 Maven Shade 打包 Zero [#package-zero-with-maven-shade]

在单独的 `hello-zero/` 目录中创建以下 `pom.xml`。Zero 依赖使用默认的 `compile` 作用域，Shade 会把它打进插件。运行时由服务器提供 Paper API 和 Adventure。

<!-- hello-zero: pom.xml -->

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.example</groupId>
  <artifactId>hello-zero</artifactId>
  <version>1.0.0</version>

  <properties>
    <maven.compiler.release>25</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  </properties>

  <repositories>
    <repository>
      <id>papermc</id>
      <url>https://repo.papermc.io/repository/maven-public/</url>
    </repository>
  </repositories>

  <dependencies>
    <dependency>
      <groupId>com.ultikits</groupId>
      <artifactId>UltiKits-Zero-Paper</artifactId>
      <version>0.9.0</version>
    </dependency>
    <dependency>
      <groupId>io.papermc.paper</groupId>
      <artifactId>paper-api</artifactId>
      <version>26.3.build.258-stable</version>
      <scope>provided</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
        <version>3.16.0</version>
        <configuration>
          <parameters>true</parameters>
        </configuration>
      </plugin>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-shade-plugin</artifactId>
        <version>3.6.2</version>
        <executions>
          <execution>
            <phase>package</phase>
            <goals><goal>shade</goal></goals>
            <configuration>
              <createDependencyReducedPom>false</createDependencyReducedPom>
              <relocations>
                <relocation>
                  <pattern>com.ultikits.zero</pattern>
                  <shadedPattern>com.example.libs.hellozero.zero</shadedPattern>
                </relocation>
              </relocations>
            </configuration>
          </execution>
        </executions>
      </plugin>
    </plugins>
  </build>
</project>
```

重定位后的包名应位于插件的扫描前缀之外。请保持 JAR 精简功能关闭，以免打包时移除通过注解发现的类。不要重定位 Paper、Adventure、SnakeYAML 或 Gson。若随插件分发 Zero，请附上 Zero 的 [MIT 许可声明](../LICENSE)。

创建 `src/main/resources/plugin.yml` 并写入以下内容。Zero 会负责注册命令，因此无需填写 `commands`。

<!-- hello-zero: src/main/resources/plugin.yml -->

```yaml
name: HelloZero
main: com.example.hellozero.HelloZero
version: '1.0.0'
api-version: '1.21'
```

**使用 Shade 打包的项目可以直接进入[创建插件](#2-create-the-plugin)。** 以下两种方式适用于交由 Paper 单独加载 Zero 的插件。每个插件只能选择一种加载方式。

### 使用 Paper 的 libraries 声明 [#paper-libraries]

如果 Paper 配置的 Maven 镜像提供完全匹配的构件坐标，且服务器能在首次启动时访问该镜像，就可以使用这种方式。请从上面的 POM 中移除 `maven-shade-plugin`，为 Zero 依赖添加 `<scope>provided</scope>`，并在 `plugin.yml` 顶层追加以下内容。

```yaml
libraries:
  - com.ultikits:UltiKits-Zero-Paper:0.9.0
```

Paper 会在加载插件主类之前解析依赖。若此时解析失败，`onEnable()` 将不会执行。可使用 [libraries 示例](/docs/cookbook/libraries-sample)做一次最小化的类路径检查。

### 使用 Paper 插件加载器 [#paper-plugin-loader]

如果插件已使用 `paper-plugin.yml`，请像 libraries 示例那样将 Zero 的作用域设为 `provided` 并移除 Shade。将 Shade 示例中的四个插件描述字段写入 `src/main/resources/paper-plugin.yml`，再添加 `loader` 字段。只保留这一份描述文件，并省略 `libraries`。

```yaml
loader: com.example.loader.ZeroLoader
```

新建 `src/main/java/com/example/loader/ZeroLoader.java`。Paper 加载这个类时 Zero 还不可用，因此在这里请只使用服务端提供的加载器 API。解析器需要指定仓库，构件坐标也必须与编译插件时完全一致。

```java
package com.example.loader;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;

public final class ZeroLoader implements PluginLoader {
    @Override
    public void classloader(PluginClasspathBuilder builder) {
        MavenLibraryResolver resolver = new MavenLibraryResolver();
        resolver.addRepository(new RemoteRepository.Builder(
                "central", "default", MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR).build());
        resolver.addDependency(new Dependency(
                new DefaultArtifact("com.ultikits:UltiKits-Zero-Paper:0.9.0"), null));
        builder.addLibrary(resolver);
    }
}
```

这种方式使用 Paper 的实验性加载器 API。分发插件前，请在全新的服务器上使用计划部署的镜像测试依赖解析。类加载和包重定位的具体约定见[兼容性策略](/docs/advanced/compatibility)。

## 2. 创建插件

使用[添加依赖](#1-add-the-library)一节中的 POM 和**一份**插件描述文件。下面将补齐使用 Shade 打包的 `HelloZero` 示例。

```text
hello-zero/
├── pom.xml
└── src/main/
    ├── java/com/example/hellozero/
    │   ├── HelloZero.java
    │   └── HelloCommand.java
    └── resources/
        ├── plugin.yml
        └── messages/en.yml
```

### 编写问候语 [#write-the-greeting]

新建 `src/main/resources/messages/en.yml`。文件名指定语言为英语，嵌套的键组成路径 `hello.greeting`。命令执行时会提供 `<name>` 的值。

<!-- hello-zero: src/main/resources/messages/en.yml -->

```yaml
hello:
  greeting: "<green>Hello, <name>!</green>"
```

### 在激活前准备消息文件 [#prepare-the-catalog-before-activation]

在 `src/main/java/com/example/hellozero/HelloZero.java` 中继承 `ZeroPlugin`。默认扫描范围包括当前 JAR 内的 `com.example.hellozero` 包及其子包。`configure` 在激活前执行，因此可以在命令请求 `Messages` 前复制消息文件。先检查文件是否存在，就能在服务器重启后保留管理员的修改。

<!-- hello-zero: src/main/java/com/example/hellozero/HelloZero.java -->

```java
package com.example.hellozero;

import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.platform.paper.ZeroPlugin;
import java.io.File;

public final class HelloZero extends ZeroPlugin {
    @Override
    protected void configure(ZeroBuilder builder) {
        String path = "messages/en.yml";
        if (!new File(getDataFolder(), path).exists()) {
            saveResource(path, false);
        }
    }
}
```

平台从插件的数据目录读取消息文件。仅将资源打进 JAR 时，消息加载器无法找到它。如果插件无需初始化或额外声明，可省略 `configure`。如需扫描同一 JAR 内的另一个包，可在此调用 `builder.scan("com.example.shared")`，也可以[显式声明类](/docs/getting-started/progressive-adoption)。

### 通过注解注册命令 [#register-a-command-by-annotation]

将以下顶层类保存为 `src/main/java/com/example/hellozero/HelloCommand.java`。Zero 会向构造器注入 `Messages` 实例，根据 `CommandSender` 推断发送者，并绑定必填参数 `<name>`。名字按普通文本处理，所以命令中提到的玩家无需在线。

<!-- hello-zero: src/main/java/com/example/hellozero/HelloCommand.java -->

```java
package com.example.hellozero;

import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.kernel.command.annotation.Arg;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import org.bukkit.command.CommandSender;

@Command(name = "hello", description = "Greet someone")
public final class HelloCommand {
    private final Messages messages;

    public HelloCommand(Messages messages) {
        this.messages = messages;
    }

    @Subcommand("<name>")
    public void hello(CommandSender sender, @Arg("name") String name) {
        messages.send(sender, "hello.greeting",
                com.ultikits.zero.kernel.text.Arg.string("name", name));
    }
}
```

这里的两种 `Arg` 各有用途。命令注解读取参数，文本占位符则按字面值插入参数内容，避免将玩家的输入解析为 MiniMessage 标签。

### 构建与验证 [#build-and-verify]

在 `hello-zero/` 目录中运行以下命令。如果只有 Zero 仓库提供的 Maven Wrapper，请将 `mvn` 替换为该仓库下 `mvnw` 脚本的路径。

```bash
mvn --version
mvn -B -ntp clean package
jar tf target/hello-zero-1.0.0.jar
```

1. 确认 Maven 报告使用 Java 25。JAR 中应包含插件描述文件、`messages/en.yml` 和两个插件类。若使用 Shade，还应包含 `com/example/libs/hellozero/zero/Zero.class`。
2. 停止测试服务器，将 `target/hello-zero-1.0.0.jar` 复制到 `plugins/`。**只复制这一份 JAR**，跳过 Shade 保留的 `original-` 前缀文件。
3. 启动 Paper。找到包含 `[UltiKits Zero] Scanned` 的日志行，确认其中显示一条命令和一条路由。检查 `plugins/HelloZero/messages/en.yml` 是否存在。
4. 在控制台执行 `hello Alex`，或在游戏内执行 `/hello Alex`。发送者应该看到 **Hello, Alex!**。执行 `/hello help` 可查看自动生成的用法说明。
5. 修改服务器上 `en.yml` 中的问候语并重启。下一次执行命令时应显示新内容。若修改了命令树，也需要重启服务器。

### 排查首次运行中的问题 [#troubleshoot-the-first-run]

| 现象 | 检查方法 |
| --- | --- |
| Maven 无法解析 `com.ultikits` | 使用构建插件时的同一套 Maven 设置，将当前检出的版本安装到本地。 |
| Zero 类触发 `NoClassDefFoundError` | 使用 Shade 时，检查打包后的 JAR，并从 Zero 依赖中移除 `provided`。交由 Paper 解析时，检查服务器日志、镜像和版本。 |
| 无法解析 `ZeroPlugin` | 使用 `com.ultikits.zero.platform.paper.ZeroPlugin`，并确保编译类路径包含 `UltiKits-Zero-Paper`。 |
| 没有找到命令 | 将 `HelloCommand` 作为顶层类放在扫描范围内。普通 `JavaPlugin` 需要显式声明或扫描。 |
| 启动时出现 `ZERO-1101` | 从插件描述文件中删除重复的命令定义，或选择其他插件尚未使用的根命令名。 |
| 启动时出现 `ZERO-1102` | 将路由方法改为返回 `void` 的公开实例方法。 |
| 聊天中显示消息键，或日志记录 `ZERO-5004` | 检查 `plugins/HelloZero/messages/` 下的文件、YAML 缩进和完整键路径。 |

遇到激活失败时，请先读完异常中包含的全部诊断信息再重启。后续检查步骤见[故障排查](/docs/getting-started/troubleshooting)，各错误码的修复方法见[错误码目录](/docs/development/error-codes)。

### 扩展插件 [#extend-the-plugin]

`ZeroPlugin` 负责激活和关闭。需要访问运行中实例的工作可以放在 `onZeroEnabled(Zero)` 中，清理工作则放在 `onZeroDisabled(Zero)` 中。执行后者时，`zero()` 访问器持有的引用已被清空，请直接使用传入的实例。在命令和组件中优先使用构造器注入。当声明或访问器首次需要某项服务时，Zero 才会初始化该服务。

| 目标 | 继续阅读 |
| --- | --- |
| 添加权限、冷却时间或输入建议 | [命令](/docs/guides/commands) |
| 校验 YAML、保存修改并重载已绑定的模型 | [配置](/docs/guides/configuration) |
| 本地化问候语、标题和动作栏 | [消息](/docs/guides/messages) |
| 保存玩家记录或在事务中组合多次写入 | [数据](/docs/guides/data) |
| 创建物品、菜单或表单 | [物品](/docs/guides/items)和[菜单与对话框](/docs/guides/menus-and-dialogs) |
| 执行延迟任务或注册监听器 | [调度](/docs/guides/scheduling) |
| 把异步结果送回玩家上下文 | [调度](/docs/guides/scheduling)和[执行上下文](/docs/api-reference/execution) |
| 观察状态或异步加载值 | [信号](/docs/guides/signals) |
| 查找玩家、实体或已加载的区块 | [选择器](/docs/guides/selection) |
| 保留现有 `JavaPlugin` 的生命周期 | [渐进式接入](/docs/getting-started/progressive-adoption) |
| 移植 UltiTools 模块 | [迁移指南](/docs/guides/migration-from-ultitools) |
| 组合多项功能 | [示例与配方](/docs/cookbook) |
