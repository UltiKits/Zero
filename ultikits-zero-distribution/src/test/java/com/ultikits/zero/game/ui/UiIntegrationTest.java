package com.ultikits.zero.game.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.Zero;
import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.testfixtures.demo.Point;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.kyori.adventure.text.Component;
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
                Zero.builder(plugin)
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
    void menusDispatchClicks() {
        PlayerMock player = server.addPlayer("Ada");
        AtomicBoolean clicked = new AtomicBoolean();
        Menu menu =
                Menu.builder(Text.plain("Demo menu"), 3)
                        .button(
                                4,
                                Button.of(
                                        Items.builder(Material.STONE)
                                                .name(Text.plain("Press"))
                                                .build(),
                                        value -> clicked.set(true)))
                        .build();

        zero.ui().open(player, menu);

        assertThat(player.getOpenInventory().getTopInventory().getSize()).isEqualTo(27);
        player.simulateInventoryClick(4);
        assertThat(clicked).isTrue();
    }

    @Test
    void confirmationsRunTheChosenAction() {
        PlayerMock player = server.addPlayer("Grace");
        AtomicBoolean confirmed = new AtomicBoolean();
        AtomicBoolean cancelled = new AtomicBoolean();
        Confirm confirm =
                Confirm.builder(Text.plain("Sure?"), Text.plain("Continue?"))
                        .onConfirm(value -> confirmed.set(true))
                        .onCancel(value -> cancelled.set(true))
                        .build();

        zero.ui().confirm(player, confirm);
        player.simulateInventoryClick(11);

        assertThat(confirmed).isTrue();
        assertThat(cancelled).isFalse();
    }

    @Test
    void formsCollectChatAnswers() throws InterruptedException {
        PlayerMock player = server.addPlayer("Linus");
        AtomicReference<Map<String, String>> submitted = new AtomicReference<>();
        Form form =
                Form.builder(Text.plain("Tell me"))
                        .field("name", Text.plain("Name"), true)
                        .onSubmit(submitted::set)
                        .build();

        zero.ui().form(player, form);
        AsyncChatEvent event =
                new AsyncChatEvent(
                        true,
                        player,
                        Set.of(player),
                        ChatRenderer.defaultRenderer(),
                        Component.text("Ada"),
                        Component.text("Ada"),
                        null);
        Thread thread = new Thread(() -> server.getPluginManager().callEvent(event));
        thread.start();
        thread.join();
        server.getScheduler().performTicks(1);

        assertThat(submitted.get()).containsEntry("name", "Ada");
    }

    @Test
    void noticesAreDelivered() {
        PlayerMock player = server.addPlayer("Barbara");
        zero.ui().notice(player, Notice.plain("Hello"));
        assertThat(player.nextComponentMessage()).isNotNull();
    }
}
