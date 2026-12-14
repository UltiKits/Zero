package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.item.Items;
import com.ultikits.zero.api.ui.Button;
import com.ultikits.zero.api.ui.Menu;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.demo.Point;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Material;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class UiIntegrationTest {

    private ServerMock server;
    private TestPlugin plugin;
    private Zero zero;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        TestPlugin.class,
                        new PluginDescriptionFile("ZeroDemo", "1.0.0", TestPlugin.class.getName()));
        zero =
                Zero.builder(plugin, PaperPlatform.create(plugin))
                        .scan("com.ultikits.zero.testfixtures.demo")
                        .argument(
                                Point.class,
                                raw -> {
                                    String[] parts = raw.split(",");
                                    return new Point(
                                            Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
                                })
                        .enable();
    }

    @AfterEach
    void tearDown() {
        if (zero != null) {
            zero.close();
            zero = null;
        }
        MockBukkit.unmock();
    }

    @Test
    void menusDispatchClicksAndCloseOnce() {
        PlayerMock player = server.addPlayer("Ada");
        AtomicBoolean clicked = new AtomicBoolean();
        AtomicInteger closed = new AtomicInteger();
        Menu menu =
                Menu.builder(Text.plain("Demo menu"), 3)
                        .button(
                                4,
                                Button.of(
                                        Items.builder(Material.STONE)
                                                .name(Text.plain("Press"))
                                                .build(),
                                        value -> clicked.set(true)))
                        .onClose(viewer -> closed.incrementAndGet())
                        .build();

        zero.ui().open(player, menu);

        assertThat(player.getOpenInventory().getTopInventory().getSize()).isEqualTo(27);
        player.simulateInventoryClick(4);
        assertThat(clicked).isTrue();
        assertThat(closed).hasValue(1);
    }
}
