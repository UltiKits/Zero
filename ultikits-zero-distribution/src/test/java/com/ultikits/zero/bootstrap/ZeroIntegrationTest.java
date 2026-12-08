package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.testfixtures.demo.DemoComponent;
import com.ultikits.zero.testfixtures.demo.DemoListener;
import com.ultikits.zero.testfixtures.demo.DemoScheduled;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
    }

    @AfterEach
    void tearDown() {
        if (zero != null) {
            zero.close();
        }
        MockBukkit.unmock();
    }

    @Test
    void activatesComponentsListenersTasksAndClosesCleanly() {
        zero =
                Zero.builder(plugin)
                        .scan("com.ultikits.zero.testfixtures.demo")
                        .messages("messages")
                        .enable();

        assertThat(zero.isRunning()).isTrue();
        assertThat(DemoComponent.CONSTRUCTED).hasValue(1);
        assertThat(DemoComponent.INITIALISED).hasValue(1);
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

        PlayerMock player = server.addPlayer();
        DemoListener.JOINS.set(0);
        server.getPluginManager().callEvent(new PlayerJoinEvent(player, Component.text("joined")));
        assertThat(DemoListener.JOINS).hasValue(1);

        server.getScheduler().performTicks(3);
        assertThat(DemoScheduled.RUNS).hasValueGreaterThan(0);

        zero.close();
        assertThat(DemoComponent.DESTROYED).hasValue(1);
        assertThat(zero.isRunning()).isFalse();
        assertThatThrownBy(zero::scheduler)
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
    void declarationFailureRollsBackAndReportsTheCode() {
        assertThatThrownBy(
                        () ->
                                Zero.builder(plugin)
                                        .scan("com.ultikits.zero.testfixtures.broken")
                                        .enable())
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT));
    }
}
