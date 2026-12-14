package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.data.Query;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.demo.DemoCommand;
import com.ultikits.zero.testfixtures.demo.DemoComponent;
import com.ultikits.zero.testfixtures.demo.DemoConfig;
import com.ultikits.zero.testfixtures.demo.DemoEntity;
import com.ultikits.zero.testfixtures.demo.DemoListener;
import com.ultikits.zero.testfixtures.demo.DemoScheduled;
import com.ultikits.zero.testfixtures.demo.Point;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class ZeroIntegrationTest {

    private ServerMock server;
    private TestPlugin plugin;
    private Zero zero;

    @BeforeEach
    void setUp() throws IOException {
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        TestPlugin.class,
                        new PluginDescriptionFile("ZeroDemo", "1.0.0", TestPlugin.class.getName()));
        Path messages = plugin.getDataFolder().toPath().resolve("messages");
        Files.createDirectories(messages);
        Files.writeString(
                messages.resolve("en.yml"), "hello: \"Hello <name>\"\n", StandardCharsets.UTF_8);
        DemoComponent.CONSTRUCTED.set(0);
        DemoComponent.INITIALISED.set(0);
        DemoComponent.DESTROYED.set(0);
        DemoListener.JOINS.set(0);
        DemoScheduled.RUNS.set(0);
        DemoCommand.GREET.set(0);
        DemoCommand.SECRET.set(0);
        DemoCommand.WAIT.set(0);
        DemoCommand.POINT.set(0);
        DemoCommand.PLAYER_ONLY.set(0);
        DemoCommand.ASYNC.set(0);
        DemoCommand.FAIL.set(0);
        DemoCommand.COUNT.set(0);
        DemoCommand.ADMIN.set(0);
    }

    @AfterEach
    void tearDown() {
        if (zero != null) {
            zero.close();
        }
        MockBukkit.unmock();
    }

    @Test
    void activatesComponentsListenersTasksAndClosesCleanly() throws IOException {
        zero =
                Zero.builder(plugin, PaperPlatform.create(plugin))
                        .scan("com.ultikits.zero.testfixtures.demo")
                        .messages("messages")
                        .argument(
                                Point.class,
                                raw -> {
                                    String[] parts = raw.split(",");
                                    return new Point(
                                            Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
                                })
                        .enable();

        assertThat(zero.isRunning()).isTrue();
        assertThat(DemoComponent.CONSTRUCTED).hasValue(1);
        assertThat(DemoComponent.INITIALISED).hasValue(1);
        assertThat(DemoComponent.CONFIG.enabled()).isTrue();
        assertThat(DemoComponent.CONFIG.max()).isEqualTo(5);
        assertThat(DemoComponent.CONFIG.greeting()).isEqualTo("Hello");
        Path configFile = plugin.getDataFolder().toPath().resolve("config.yml");
        assertThat(configFile).exists();
        assertThat(Files.readString(configFile, StandardCharsets.UTF_8))
                .contains("demo:")
                .contains("enabled: true")
                .contains("# Maximum demo count.");
        Files.writeString(
                configFile,
                "demo:\n  enabled: false\n  max: 9\n  greeting: Hiya\n",
                StandardCharsets.UTF_8);
        DemoComponent.CONFIG.reload();
        assertThat(DemoComponent.CONFIG.enabled()).isFalse();
        assertThat(DemoComponent.CONFIG.max()).isEqualTo(9);
        assertThat(DemoComponent.CONFIG.greeting()).isEqualTo("Hiya");
        Files.writeString(
                configFile,
                "demo:\n  enabled: false\n  max: 99\n  greeting: Hiya\n",
                StandardCharsets.UTF_8);
        assertThatThrownBy(DemoComponent.CONFIG::reload)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONFIG_VALIDATION_FAILED));
        assertThat(DemoComponent.CONFIG.max()).isEqualTo(9);
        assertThat(zero.messages().reload()).isEqualTo(1);
        assertThat(
                        PlainTextComponentSerializer.plainText()
                                .serialize(
                                        zero.messages()
                                                .render(
                                                        zero.messages().key("hello"),
                                                        Arg.string("name", "Ada"))))
                .isEqualTo("Hello Ada");
        assertThat(
                        PlainTextComponentSerializer.plainText()
                                .serialize(zero.messages().render(Text.plain("<gold>literal"))))
                .isEqualTo("<gold>literal");

        Command demo = server.getCommandMap().getCommand("demo");
        assertThat(demo).isNotNull();
        assertThat(server.executeConsole("demo", "greet", "Alex").hasSucceeded()).isTrue();
        assertThat(DemoCommand.GREET).hasValue(1);
        assertThat(DemoCommand.lastPlayer).isEqualTo("Alex");
        assertThat(DemoCommand.lastAmount).isEqualTo(1);
        server.executeConsole("demo", "greet", "Alex", "3");
        assertThat(DemoCommand.GREET).hasValue(2);
        assertThat(DemoCommand.lastAmount).isEqualTo(3);
        server.executeConsole("demo", "point", "3,4");
        assertThat(DemoCommand.POINT).hasValue(1);
        assertThat(DemoCommand.lastPointX).isEqualTo(3);
        assertThat(DemoCommand.lastPointY).isEqualTo(4);
        server.executeConsole("demo", "args", "true", "a", "b");
        assertThat(DemoCommand.lastFlag).isTrue();
        assertThat(DemoCommand.lastRest).isEqualTo(2);
        assertThat(server.executeConsole("demo", "wait").hasSucceeded()).isTrue();
        assertThat(server.executeConsole("demo", "wait").hasSucceeded()).isTrue();
        assertThat(DemoCommand.WAIT).hasValue(1);
        server.executeConsole("demo", "count", "not-a-number");
        assertThat(DemoCommand.COUNT).hasValue(0);
        server.executeConsole("demo", "count", "2");
        assertThat(DemoCommand.COUNT).hasValue(1);
        assertThat(server.executeConsole("demo").hasSucceeded()).isTrue();
        server.executeConsole("demo", "fail");
        assertThat(DemoCommand.FAIL).hasValue(1);

        PlayerMock bob = server.addPlayer("Bob");
        demo.execute(bob, "demo", new String[] {"secret"});
        assertThat(DemoCommand.SECRET).hasValue(0);
        demo.execute(bob, "demo", new String[] {"player-only"});
        assertThat(DemoCommand.PLAYER_ONLY).hasValue(1);
        demo.execute(bob, "demo", new String[] {"admin"});
        assertThat(DemoCommand.ADMIN).hasValue(0);
        bob.setOp(true);
        demo.execute(bob, "demo", new String[] {"admin"});
        assertThat(DemoCommand.ADMIN).hasValue(1);
        server.executeConsole("demo", "player-only");
        assertThat(DemoCommand.PLAYER_ONLY).hasValue(1);
        assertThat(demo.tabComplete(bob, "demo", new String[] {"gre"})).contains("greet");
        assertThat(demo.tabComplete(bob, "demo", new String[] {"args", "t"})).contains("true");

        PlayerMock player = server.addPlayer();
        DemoListener.JOINS.set(0);
        server.getPluginManager().callEvent(new PlayerJoinEvent(player, Component.text("joined")));
        assertThat(DemoListener.JOINS).hasValue(1);

        server.getScheduler().performTicks(3);
        assertThat(DemoScheduled.RUNS).hasValueGreaterThan(0);

        assertThat(zero.config(DemoConfig.class)).isSameAs(DemoComponent.CONFIG);

        Repository<DemoEntity, String> entities = zero.data(DemoEntity.class);
        DemoEntity saved = entities.save(new DemoEntity("persisted"));
        assertThat(saved.id()).isNotBlank();
        assertThat(entities.exists(saved.id())).isTrue();
        try (DataStore.Transaction transaction = zero.dataStore().transaction()) {
            entities.save(new DemoEntity("rolled-back"));
            assertThat(entities.count()).isEqualTo(2);
            transaction.rollback();
        }
        assertThat(entities.query(Query.all())).hasSize(1);

        zero.close();
        assertThat(
                        Files.readString(
                                plugin.getDataFolder().toPath().resolve("data/demo_entities.json")))
                .contains("persisted");
        assertThat(DemoComponent.DESTROYED).hasValue(1);
        assertThat(zero.isRunning()).isFalse();
        assertThatThrownBy(zero::scheduler)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
        assertThatThrownBy(zero::messages)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));

        DemoListener.JOINS.set(0);
        server.getPluginManager()
                .callEvent(new PlayerJoinEvent(player, Component.text("joined again")));
        assertThat(DemoListener.JOINS).hasValue(0);
        zero = null;
    }

    @Test
    void duplicateBuilderRegistrationsAreRejected() {
        assertThatThrownBy(
                        () ->
                                Zero.builder(plugin, PaperPlatform.create(plugin))
                                        .argument(String.class, value -> value)
                                        .argument(String.class, value -> value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate argument");
        assertThatThrownBy(
                        () ->
                                Zero.builder(plugin, PaperPlatform.create(plugin))
                                        .suggestion("homes", (sender, prefix) -> List.of())
                                        .suggestion("homes", (sender, prefix) -> List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate suggestion");
    }

    @Test
    void declarationFailureRollsBackAndReportsTheCode() {
        assertThatThrownBy(
                        () ->
                                Zero.builder(plugin, PaperPlatform.create(plugin))
                                        .scan("com.ultikits.zero.testfixtures.broken")
                                        .enable())
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT));
    }
}
