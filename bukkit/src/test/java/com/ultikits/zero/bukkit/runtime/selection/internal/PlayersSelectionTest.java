package com.ultikits.zero.bukkit.runtime.selection.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.api.runtime.selection.LiveSelection;
import com.ultikits.zero.bukkit.runtime.internal.BukkitRuntimeBackend;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

class PlayersSelectionTest {

    private ServerMock server;
    private PluginMock plugin;
    private World world;
    private BukkitSelectionService selection;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("ZeroSelection");
        world = server.addSimpleWorld("players-world");
        selection = new BukkitSelectionService(plugin, new BukkitRuntimeBackend(plugin));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void onlinePlayersAreOrderedByNameIgnoringCase() {
        PlayerMock bob = addPlayer("Bob", 0, 64, 0);
        PlayerMock alice = addPlayer("alice", 0, 64, 0);

        assertThat(selection.onlinePlayers().toList()).containsExactly(alice, bob);
        assertThat(selection.onlinePlayers().count()).isEqualTo(2);
    }

    @Test
    void nearUsesWorldRadiusAndDistanceOrder() {
        PlayerMock center = addPlayer("Center", 0, 64, 0);
        PlayerMock near = addPlayer("Near", 3, 64, 0);
        PlayerMock far = addPlayer("Far", 10, 64, 0);
        PlayerMock otherWorld = server.addPlayer("OtherWorld");
        otherWorld.setLocation(new Location(server.addSimpleWorld("elsewhere"), 1, 64, 0));

        assertThat(selection.playersNear(new Location(world, 0, 64, 0), 5).toList())
                .containsExactly(center, near);
        assertThat(selection.playersNear(new Location(world, 0, 64, 0), 2.9).toList())
                .containsExactly(center);
        assertThat(selection.playersNear(new Location(world, 0, 64, 0), 4.9).toList())
                .doesNotContain(far);
    }

    @Test
    void nearCopiesTheAnchorLocation() {
        PlayerMock player = addPlayer("Anchor", 0, 64, 0);
        Location anchor = new Location(world, 0, 64, 0);
        LiveSelection<Player> selectionAtAnchor = selection.playersNear(anchor, 5);

        anchor.setX(100);

        assertThat(selectionAtAnchor.toList()).containsExactly(player);
    }

    @Test
    void nearRejectsInvalidArguments() {
        assertThatThrownBy(() -> selection.playersNear(null, 1))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("location");
        assertThatThrownBy(() -> selection.playersNear(new Location(null, 0, 0, 0), 1))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("location.world");
        assertThatThrownBy(() -> selection.playersNear(new Location(world, 0, 0, 0), -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("radius");
        assertThatThrownBy(() -> selection.playersNear(new Location(world, 0, 0, 0), Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                selection.playersNear(
                                        new Location(world, 0, 0, 0), Double.POSITIVE_INFINITY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void permissionSelectionIsLive() {
        PlayerMock vip = addPlayer("Vip", 0, 64, 0);
        PlayerMock regular = addPlayer("Regular", 0, 64, 0);
        PermissionAttachment attachment = vip.addAttachment(plugin, "vip", true);
        vip.recalculatePermissions();

        LiveSelection<Player> selectionByPermission = selection.playersWithPermission("vip");
        assertThat(selectionByPermission.toList()).containsExactly(vip).doesNotContain(regular);

        vip.removeAttachment(attachment);
        vip.recalculatePermissions();

        assertThat(selectionByPermission.toList()).isEmpty();
    }

    @Test
    void permissionSelectionRejectsNullAndBlankNodes() {
        assertThatThrownBy(() -> selection.playersWithPermission(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("permission");
        assertThatThrownBy(() -> selection.playersWithPermission("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void handlesAreLiveAndTrackPresence() {
        PlayerMock player = addPlayer("Handle", 2, 64, 3);
        UUID uuid = player.getUniqueId();

        var handle = selection.player(uuid);

        assertThat(handle.uuid()).isEqualTo(uuid);
        assertThat(handle.isPresent()).isTrue();
        assertThat(handle.toOptional()).contains(player);
        assertThat(handle.name().get()).isEqualTo("Handle");
        assertThat(handle.location().get()).isEqualTo(player.getLocation());

        player.disconnect();

        assertThat(handle.isPresent()).isFalse();
        assertThat(handle.toOptional()).isEmpty();
        assertThat(handle.name().toOptional()).isEmpty();
        assertThat(handle.location().toOptional()).isEmpty();
    }

    @Test
    void playerHandleRejectsNullUuid() {
        assertThatThrownBy(() -> selection.player(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("uuid");
    }

    private PlayerMock addPlayer(String name, double x, double y, double z) {
        PlayerMock player = server.addPlayer(name);
        player.setLocation(new Location(world, x, y, z));
        return player;
    }
}
