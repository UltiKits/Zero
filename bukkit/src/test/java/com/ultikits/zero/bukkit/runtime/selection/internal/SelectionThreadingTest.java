package com.ultikits.zero.bukkit.runtime.selection.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.ultikits.zero.api.runtime.selection.LiveSelection;
import com.ultikits.zero.api.runtime.selection.PlayerHandle;
import com.ultikits.zero.api.runtime.selection.Selection;
import com.ultikits.zero.api.runtime.selection.SnapshotSelection;
import com.ultikits.zero.bukkit.runtime.internal.BukkitRuntimeBackend;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

@Timeout(30)
class SelectionThreadingTest {

    private ServerMock server;
    private World world;
    private BukkitSelectionService selection;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        PluginMock plugin = MockBukkit.createMockPlugin("ZeroSelection");
        world = server.addSimpleWorld("threading-world");
        selection = new BukkitSelectionService(plugin, new BukkitRuntimeBackend(plugin));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void liveTerminalOperationsRequireTheServerThread() {
        LiveSelection<Player> live = selection.onlinePlayers();

        assertOffThread(live::toList);
        assertOffThread(live::count);
        assertOffThread(live::exists);
        assertOffThread(() -> live.forEach(Player::getName));
    }

    @Test
    void freezingALiveSelectionRequiresTheServerThread() {
        LiveSelection<Player> live = selection.onlinePlayers();

        assertOffThread(live::snapshot);
        assertOffThread(live::first);
    }

    @Test
    void snapshotOperationsWorkOffThread() {
        PlayerMock player = server.addPlayer("Snapshot");
        player.setLocation(new Location(world, 0, 64, 0));
        SnapshotSelection<Player> snapshot = selection.onlinePlayers().snapshot();

        assertThat(runOffThread(() -> assertThat(snapshot.toList()).containsExactly(player)))
                .isNull();
        assertThat(runOffThread(() -> assertThat(snapshot.count()).isEqualTo(1))).isNull();
        assertThat(runOffThread(() -> assertThat(snapshot.first().get()).isSameAs(player)))
                .isNull();
        assertThat(runOffThread(() -> snapshot.forEach(Player::getName))).isNull();
    }

    @Test
    void factoriesAndEmptySelectionWorkOffThread() {
        assertThat(
                        runOffThread(
                                () -> {
                                    Selection<Player> live = selection.onlinePlayers();
                                    Selection<Player> empty = Selection.empty();
                                    assertThat(live).isNotNull();
                                    assertThat(empty.count()).isZero();
                                    assertThat(selection.player(UUID.randomUUID()).uuid())
                                            .isNotNull();
                                    assertThat(selection.entity(UUID.randomUUID()).uuid())
                                            .isNotNull();
                                }))
                .isNull();
    }

    @Test
    void handleAccessRequiresTheServerThread() {
        PlayerMock player = server.addPlayer("Handle");
        player.setLocation(new Location(world, 0, 64, 0));
        PlayerHandle handle = selection.player(player.getUniqueId());

        assertOffThread(handle::isPresent);
        assertOffThread(() -> handle.name().get());
        assertOffThread(() -> handle.health().set(10));
        assertThatCode(handle::name).doesNotThrowAnyException();
    }

    private static void assertOffThread(Runnable action) {
        Throwable failure = runOffThread(action);

        assertThat(failure)
                .as("off-thread selection access")
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        throwable ->
                                assertThat(((ZeroException) throwable).code())
                                        .isEqualTo(ErrorCode.SELECTION_OFF_THREAD));
    }

    private static Throwable runOffThread(Runnable action) {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(action).get(5, TimeUnit.SECONDS);
            return null;
        } catch (ExecutionException failure) {
            return failure.getCause();
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Off-thread action was interrupted", failure);
        } catch (TimeoutException failure) {
            throw new AssertionError("Off-thread action timed out", failure);
        } finally {
            executor.shutdownNow();
        }
    }
}
