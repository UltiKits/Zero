package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.runtime.Ticks;
import com.ultikits.zero.api.runtime.listener.ZeroListener;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.progressive.CountingPlatform;
import com.ultikits.zero.testfixtures.progressive.PlainPlugin;
import java.util.concurrent.atomic.AtomicReference;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.block.BlockMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

/** End-to-end temporary listeners: dispatch, self-removal, expiry, cleanup and thread rules. */
class ZeroTemporaryListenerTest {

    private ServerMock server;
    private PlainPlugin plugin;
    private Zero zero;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        PlainPlugin.class,
                        new PluginDescriptionFile(
                                "ZeroTemporaryListener", "1.0.0", PlainPlugin.class.getName()));
        zero = Zero.builder(plugin).enable();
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
    void theFilterSelectsOnePlayerAndTheHandlerRemovesTheListener() {
        PlayerMock target = server.addPlayer("Target");
        PlayerMock other = server.addPlayer("Other");
        int[] handled = {0};
        ZeroListener listener =
                zero.listener(PlayerJoinEvent.class)
                        .filter(event -> event.getPlayer().equals(target))
                        .eventHandler(
                                event -> {
                                    handled[0]++;
                                    return true;
                                })
                        .build();
        listener.register();

        join(other);
        assertThat(handled[0]).isZero();

        join(target);
        join(target);

        assertThat(handled[0]).isEqualTo(1);
        assertThat(listener.isRegistered()).isFalse();
    }

    @Test
    void theBlockSelectionShapeFromTheGuideWorks() {
        WorldMock world = server.addSimpleWorld("world");
        BlockMock block = world.getBlockAt(0, 64, 0);
        PlayerMock player = server.addPlayer("Selector");
        int[] handled = {0};
        ZeroListener listener =
                zero.listener(PlayerInteractEvent.class)
                        .ignoreCancelled(true)
                        .filter(
                                event ->
                                        event.getPlayer().equals(player)
                                                && event.getClickedBlock() != null)
                        .eventHandler(
                                event -> {
                                    handled[0]++;
                                    return true;
                                })
                        .build();
        listener.register();

        server.getPluginManager()
                .callEvent(
                        new PlayerInteractEvent(
                                player,
                                Action.RIGHT_CLICK_BLOCK,
                                new ItemStack(Material.STONE),
                                block,
                                BlockFace.UP));

        assertThat(handled[0]).isEqualTo(1);
        assertThat(listener.isRegistered()).isFalse();
    }

    @Test
    void listenBuildsAndRegistersDirectly() {
        PlayerMock player = server.addPlayer("Direct");
        int[] handled = {0};

        ZeroListener listener =
                zero.listener(PlayerJoinEvent.class)
                        .listen(
                                event -> {
                                    handled[0]++;
                                    return false;
                                });

        join(player);
        join(player);

        assertThat(handled[0]).isEqualTo(2);
        assertThat(listener.isRegistered()).isTrue();
    }

    @Test
    void expiryRemovesTheListenerWithoutAnEvent() {
        int[] handled = {0};
        ZeroListener listener =
                zero.listener(PlayerJoinEvent.class)
                        .expiresAfter(Ticks.of(1))
                        .eventHandler(
                                event -> {
                                    handled[0]++;
                                    return false;
                                })
                        .build();
        listener.register();

        server.getScheduler().performTicks(2);

        assertThat(listener.isRegistered()).isFalse();
        assertThat(handled[0]).isZero();
    }

    @Test
    void closeUnregistersRemainingListenersAndRejectsNewOnes() {
        PlayerMock player = server.addPlayer("Closer");
        int[] handled = {0};
        ZeroListener listener =
                zero.listener(PlayerJoinEvent.class)
                        .eventHandler(
                                event -> {
                                    handled[0]++;
                                    return false;
                                })
                        .build();
        listener.register();

        Zero closed = zero;
        zero.close();
        zero = null;

        assertThat(listener.isRegistered()).isFalse();
        join(player);
        assertThat(handled[0]).isZero();
        assertThatThrownBy(() -> closed.listener(PlayerJoinEvent.class))
                .isInstanceOfSatisfying(
                        ZeroException.class,
                        failure ->
                                assertThat(failure.code()).isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
    }

    @Test
    void registrationOffTheGlobalThreadFails() throws InterruptedException {
        ZeroListener listener =
                zero.listener(PlayerJoinEvent.class).eventHandler(event -> false).build();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread =
                new Thread(
                        () -> {
                            try {
                                listener.register();
                            } catch (Throwable throwable) {
                                failure.set(throwable);
                            }
                        },
                        "temporary-listener-off-thread");
        thread.start();
        thread.join(5_000);

        assertThat(thread.isAlive()).as("off-thread registration did not finish").isFalse();
        assertThat(failure.get())
                .isInstanceOfSatisfying(
                        ZeroException.class,
                        thrown ->
                                assertThat(thrown.code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_OFF_THREAD));
        assertThat(listener.isRegistered()).isFalse();
    }

    @Test
    void theRegistrationPortIsCreatedOnFirstUseOnly() {
        zero.close();
        zero = null;
        CountingPlatform platform = new CountingPlatform(PaperPlatform.create(plugin));

        zero = Zero.builder(plugin, platform).enable();
        assertThat(platform.listenerRegistrar).hasValue(0);

        zero.listener(PlayerJoinEvent.class).eventHandler(event -> false).build();
        zero.listener(PlayerJoinEvent.class).eventHandler(event -> false).build();

        assertThat(platform.listenerRegistrar).hasValue(1);
    }

    private void join(PlayerMock player) {
        server.getPluginManager().callEvent(new PlayerJoinEvent(player, Component.text("joined")));
    }
}
