package com.ultikits.zero.bukkit.runtime.selection.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.api.runtime.selection.LiveSelection;
import com.ultikits.zero.api.runtime.selection.SnapshotSelection;
import com.ultikits.zero.bukkit.runtime.internal.BukkitRuntimeBackend;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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

class EntitiesSelectionTest {

    private final Comparator<Entity> uuidOrder = Comparator.comparing(Entity::getUniqueId);

    private ServerMock server;
    private World world;
    private BukkitSelectionService selection;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        PluginMock plugin = MockBukkit.createMockPlugin("ZeroSelection");
        world = server.addSimpleWorld("entities-world");
        selection = new BukkitSelectionService(plugin, new BukkitRuntimeBackend(plugin));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void typeSearchesEveryLoadedWorldInUuidOrder() {
        World other = server.addSimpleWorld("other-entities-world");
        Entity zombie = spawn(world, 0, 64, 0, EntityType.ZOMBIE);
        Entity skeleton = spawn(world, 1, 64, 0, EntityType.SKELETON);
        Entity otherZombie = spawn(other, 0, 64, 0, EntityType.ZOMBIE);

        assertThat(selection.entitiesOfType(EntityType.ZOMBIE).toList())
                .containsExactlyElementsOf(sorted(zombie, otherZombie));
        assertThat(selection.entitiesOfType(EntityType.SKELETON).toList())
                .containsExactly(skeleton);
    }

    @Test
    void inWorldOnlySelectsThatWorld() {
        World other = server.addSimpleWorld("other-entities-world");
        Entity zombie = spawn(world, 0, 64, 0, EntityType.ZOMBIE);
        Entity otherZombie = spawn(other, 0, 64, 0, EntityType.ZOMBIE);

        assertThat(selection.entitiesInWorld(world).toList()).containsExactly(zombie);
        assertThat(selection.entitiesInWorld(other).toList()).containsExactly(otherZombie);
    }

    @Test
    void nearUsesSphereWorldAndDistanceOrder() {
        Entity near = spawn(world, 1, 64, 0, EntityType.ZOMBIE);
        Entity mid = spawn(world, 2, 64, 0, EntityType.SKELETON);
        Entity far = spawn(world, 4, 64, 0, EntityType.ZOMBIE);
        World other = server.addSimpleWorld("other-entities-world");
        spawn(other, 1, 64, 0, EntityType.ZOMBIE);

        assertThat(selection.entitiesNear(new Location(world, 0, 64, 0), 2.5).toList())
                .containsExactly(near, mid);
        assertThat(selection.entitiesNear(new Location(world, 0, 64, 0), 1).toList())
                .containsExactly(near);
        assertThat(selection.entitiesNear(new Location(world, 0, 64, 0), 3).toList())
                .doesNotContain(far);
    }

    @Test
    void nearIncludesPlayersAndHandlesRadiusZero() {
        PlayerMock player = server.addPlayer("NearPlayer");
        player.setLocation(new Location(world, 0, 64, 0));
        Entity atAnchor = spawn(world, 0, 64, 0, EntityType.ZOMBIE);
        Entity away = spawn(world, 0.01, 64, 0, EntityType.ZOMBIE);

        assertThat(selection.entitiesNear(new Location(world, 0, 64, 0), 0).toList())
                .containsExactlyInAnyOrder(player, atAnchor)
                .doesNotContain(away);
    }

    @Test
    void typeSelectionIsLive() {
        LiveSelection<Entity> zombies = selection.entitiesOfType(EntityType.ZOMBIE);
        assertThat(zombies.toList()).isEmpty();

        Entity zombie = spawn(world, 0, 64, 0, EntityType.ZOMBIE);
        assertThat(zombies.toList()).containsExactly(zombie);

        zombie.remove();
        assertThat(zombies.toList()).isEmpty();
    }

    @Test
    void snapshotDoesNotSeeLaterEntities() {
        SnapshotSelection<Entity> snapshot = selection.entitiesOfType(EntityType.ZOMBIE).snapshot();
        Entity zombie = spawn(world, 0, 64, 0, EntityType.ZOMBIE);

        assertThat(snapshot.toList()).isEmpty();
        assertThat(selection.entitiesOfType(EntityType.ZOMBIE).toList()).containsExactly(zombie);
    }

    @Test
    void factoriesRejectInvalidArguments() {
        assertThatThrownBy(() -> selection.entitiesNear(null, 1))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("location");
        assertThatThrownBy(() -> selection.entitiesNear(new Location(world, 0, 0, 0), -0.1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> selection.entitiesOfType(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("type");
        assertThatThrownBy(() -> selection.entitiesInWorld(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("world");
    }

    private Entity spawn(World target, double x, double y, double z, EntityType type) {
        return target.spawnEntity(new Location(target, x, y, z), type);
    }

    private List<Entity> sorted(Entity... entities) {
        List<Entity> result = new ArrayList<>(List.of(entities));
        result.sort(uuidOrder);
        return result;
    }
}
