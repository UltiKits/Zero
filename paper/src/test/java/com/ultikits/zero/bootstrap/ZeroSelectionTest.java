package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import com.ultikits.zero.testfixtures.selection.SelectionComponent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** The composition root wires the selection service and injects it into a component. */
class ZeroSelectionTest {

    private ServerMock server;
    private TestPlugin plugin;
    private Zero zero;

    @BeforeEach
    void setUp() throws IOException {
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        TestPlugin.class,
                        new PluginDescriptionFile(
                                "ZeroSelection", "1.0.0", TestPlugin.class.getName()));
        Path messages = plugin.getDataFolder().toPath().resolve("messages");
        Files.createDirectories(messages);
        Files.writeString(messages.resolve("en.yml"), "hello: \"Hello\"\n", StandardCharsets.UTF_8);
        SelectionComponent.INJECTED = null;
    }

    @AfterEach
    void tearDown() {
        if (zero != null) {
            zero.close();
        }
        MockBukkit.unmock();
    }

    @Test
    void selectionServiceIsInjectedAndQueriesLivePlayers() {
        World world = server.addSimpleWorld("selection-world");
        PlayerMock player = server.addPlayer("Selection");
        player.setLocation(new Location(world, 0, 64, 0));

        zero =
                Zero.builder(plugin, PaperPlatform.create(plugin))
                        .scan("com.ultikits.zero.testfixtures.selection")
                        .messages("messages")
                        .enable();

        assertThat(SelectionComponent.INJECTED).isSameAs(zero.selection());
        assertThat(zero.selection().onlinePlayers().toList()).containsExactly(player);
        assertThat(zero.selection().playersNear(new Location(world, 0, 64, 0), 0).toList())
                .containsExactly(player);
        assertThat(zero.selection().player(player.getUniqueId()).name().get())
                .isEqualTo("Selection");
    }

    @Test
    void selectionAccessIsClosedWithTheInstance() {
        zero =
                Zero.builder(plugin, PaperPlatform.create(plugin))
                        .scan("com.ultikits.zero.testfixtures.selection")
                        .messages("messages")
                        .enable();

        zero.close();

        assertThatThrownBy(zero::selection)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
        zero = null;
    }
}
