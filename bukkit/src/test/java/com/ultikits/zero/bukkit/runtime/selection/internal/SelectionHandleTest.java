package com.ultikits.zero.bukkit.runtime.selection.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.api.runtime.selection.EntityHandle;
import com.ultikits.zero.api.runtime.selection.PlayerHandle;
import com.ultikits.zero.bukkit.runtime.internal.BukkitRuntimeBackend;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

class SelectionHandleTest {

    private ServerMock server;
    private World world;
    private BukkitSelectionService selection;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        PluginMock plugin = MockBukkit.createMockPlugin("ZeroSelection");
        world = server.addSimpleWorld("handles-world");
        selection = new BukkitSelectionService(plugin, new BukkitRuntimeBackend(plugin));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void playerHandleExposesNameHealthAndLocation() {
        PlayerMock player = server.addPlayer("Handle");
        player.setLocation(new Location(world, 1.5, 65, -2.5));
        PlayerHandle handle = selection.player(player.getUniqueId());

        assertThat(handle.name().get()).isEqualTo("Handle");
        assertThat(handle.name().toOptional()).contains("Handle");
        assertThat(handle.health().get()).isEqualTo(player.getHealth());
        assertThat(handle.location().get()).isEqualTo(player.getLocation());
        assertThat(handle.toOptional()).contains(player);
    }

    @Test
    void playerHealthWritesThrough() {
        PlayerMock player = server.addPlayer("Health");
        player.setLocation(new Location(world, 0, 64, 0));
        PlayerHandle handle = selection.player(player.getUniqueId());

        handle.health().set(10);

        assertThat(player.getHealth()).isEqualTo(10);
        assertThat(handle.health().get()).isEqualTo(10);
    }

    @Test
    void playerLocationReadsAreDefensiveCopies() {
        PlayerMock player = server.addPlayer("Location");
        player.setLocation(new Location(world, 1, 64, 2));
        PlayerHandle handle = selection.player(player.getUniqueId());

        Location first = handle.location().get();
        first.setX(100);

        assertThat(handle.location().get().getX()).isEqualTo(1);
    }

    @Test
    void playerTeleportWritesThrough() {
        PlayerMock player = server.addPlayer("Teleport");
        player.setLocation(new Location(world, 0, 64, 0));
        PlayerHandle handle = selection.player(player.getUniqueId());

        assertThat(handle.teleport(new Location(world, 10, 64, 10))).isTrue();
        assertThat(player.getLocation().getX()).isEqualTo(10);
        assertThat(handle.location().get().getZ()).isEqualTo(10);
    }

    @Test
    void playerExecuteQueuesOnTheOwningContext() {
        PlayerMock player = server.addPlayer("Execute");
        PlayerHandle handle = selection.player(player.getUniqueId());
        AtomicBoolean ran = new AtomicBoolean();

        handle.execute(() -> ran.set(true));

        assertThat(ran).isFalse();
        server.getScheduler().performTicks(1);
        assertThat(ran).isTrue();
    }

    @Test
    void absentPlayerHandleRejectsExecute() {
        PlayerHandle handle = selection.player(UUID.randomUUID());

        assertThatThrownBy(() -> handle.execute(() -> {}))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void playerIfPresentOnlyRunsWhileOnline() {
        PlayerMock player = server.addPlayer("Present");
        player.setLocation(new Location(world, 0, 64, 0));
        PlayerHandle handle = selection.player(player.getUniqueId());
        AtomicInteger visits = new AtomicInteger();

        handle.ifPresent(ignored -> visits.incrementAndGet());
        assertThat(visits).hasValue(1);

        player.disconnect();
        handle.ifPresent(ignored -> visits.incrementAndGet());

        assertThat(visits).hasValue(1);
        assertThat(handle.isPresent()).isFalse();
    }

    @Test
    void absentPlayerHandleRejectsPropertyAccessAndActions() {
        PlayerHandle handle = selection.player(UUID.randomUUID());

        assertThat(handle.isPresent()).isFalse();
        assertThat(handle.toOptional()).isEmpty();
        assertThat(handle.name().isPresent()).isFalse();
        assertThat(handle.name().toOptional()).isEmpty();
        assertThat(handle.health().isPresent()).isFalse();
        assertThat(handle.health().toOptional()).isEmpty();
        assertThat(handle.location().isPresent()).isFalse();
        assertThat(handle.location().toOptional()).isEmpty();

        assertThatThrownBy(() -> handle.name().get()).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> handle.health().get()).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> handle.health().set(10))
                .isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> handle.location().get())
                .isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> handle.teleport(new Location(world, 0, 64, 0)))
                .isInstanceOf(NoSuchElementException.class);
        assertThatCode(handle::name).doesNotThrowAnyException();
    }

    @Test
    void playerArgumentsAreValidatedBeforeTheServerIsTouched() {
        PlayerMock player = server.addPlayer("Arguments");
        player.setLocation(new Location(world, 0, 64, 0));
        PlayerHandle handle = selection.player(player.getUniqueId());

        assertThatThrownBy(() -> handle.health().set(Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> handle.health().set(Double.POSITIVE_INFINITY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> handle.teleport(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("destination");
        assertThatThrownBy(() -> handle.teleport(new Location(null, 0, 64, 0)))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("destination.world");
        assertThatThrownBy(() -> handle.ifPresent(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("action");
    }

    @Test
    void entityHandleResolvesUpdatesAndRemoves() {
        Entity zombie = world.spawnEntity(new Location(world, 0, 64, 0), EntityType.ZOMBIE);
        EntityHandle handle = selection.entity(zombie.getUniqueId());

        assertThat(handle.isPresent()).isTrue();
        assertThat(handle.toOptional()).contains(zombie);
        assertThat(handle.type().get()).isEqualTo(EntityType.ZOMBIE);
        assertThat(handle.location().get().getWorld()).isSameAs(world);
        assertThat(handle.isValid()).isTrue();

        assertThat(handle.teleport(new Location(world, 4, 64, 4))).isTrue();
        assertThat(handle.location().get().getX()).isEqualTo(4);

        handle.remove();

        assertThat(handle.isPresent()).isFalse();
        assertThat(handle.isValid()).isFalse();
        assertThat(handle.toOptional()).isEmpty();
        assertThat(handle.type().toOptional()).isEmpty();
        assertThatCode(handle::type).doesNotThrowAnyException();
        assertThatThrownBy(() -> handle.type().get()).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(handle::remove).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void absentEntityHandleIsSafeToQueryButRejectsActions() {
        EntityHandle handle = selection.entity(UUID.randomUUID());

        assertThat(handle.isPresent()).isFalse();
        assertThat(handle.isValid()).isFalse();
        assertThat(handle.toOptional()).isEmpty();
        assertThat(handle.type().toOptional()).isEmpty();
        assertThat(handle.location().toOptional()).isEmpty();
        assertThatThrownBy(() -> handle.teleport(new Location(world, 0, 64, 0)))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void entityHandleRejectsNullUuid() {
        assertThatThrownBy(() -> selection.entity(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("uuid");
    }
}
