package com.ultikits.zero.bukkit.runtime.selection.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.api.runtime.selection.LiveSelection;
import com.ultikits.zero.api.runtime.selection.SnapshotSelection;
import com.ultikits.zero.bukkit.runtime.internal.BukkitRuntimeBackend;
import java.util.List;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

class ChunksSelectionTest {

    private ServerMock server;
    private World world;
    private BukkitSelectionService selection;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        PluginMock plugin = MockBukkit.createMockPlugin("ZeroSelection");
        world = server.addSimpleWorld("chunks-world");
        selection = new BukkitSelectionService(plugin, new BukkitRuntimeBackend(plugin));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void radiusZeroSelectsTheContainingChunk() {
        Chunk center = world.getChunkAt(0, 0);

        assertThat(selection.loadedChunksNear(new Location(world, 8, 64, 8), 0).toList())
                .containsExactly(center);
    }

    @Test
    void squareRadiusOrdersNearestChunksFirst() {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                world.getChunkAt(x, z);
            }
        }

        List<Chunk> result = selection.loadedChunksNear(new Location(world, 8, 64, 8), 1).toList();

        assertThat(result).hasSize(9);
        assertThat(result.subList(0, 5))
                .extracting(chunk -> chunk.getX() + "," + chunk.getZ())
                .containsExactly("0,0", "-1,0", "0,-1", "0,1", "1,0");
    }

    @Test
    void unloadedChunksAreNotLoadedAsASideEffect() {
        Chunk loaded = world.getChunkAt(0, 0);

        List<Chunk> result = selection.loadedChunksNear(new Location(world, 8, 64, 8), 2).toList();

        assertThat(result).containsExactly(loaded);
        assertThat(world.isChunkLoaded(1, 1)).isFalse();
        assertThat(world.isChunkLoaded(2, 2)).isFalse();
    }

    @Test
    void negativeCoordinatesUseFloorDivision() {
        for (int x = -2; x <= 0; x++) {
            for (int z = -2; z <= 0; z++) {
                world.getChunkAt(x, z);
            }
        }

        List<Chunk> result =
                selection.loadedChunksNear(new Location(world, -8, 64, -8), 1).toList();

        assertThat(result).hasSize(9);
        assertThat(result.get(0)).isEqualTo(world.getChunkAt(-1, -1));
    }

    @Test
    void selectionIsLive() {
        LiveSelection<Chunk> live = selection.loadedChunksNear(new Location(world, 8, 64, 8), 1);
        assertThat(live.toList()).isEmpty();

        world.getChunkAt(0, 0);
        assertThat(live.count()).isEqualTo(1);

        world.getChunkAt(1, 0);
        assertThat(live.count()).isEqualTo(2);
    }

    @Test
    void snapshotDoesNotSeeLaterChunks() {
        world.getChunkAt(0, 0);
        SnapshotSelection<Chunk> snapshot =
                selection.loadedChunksNear(new Location(world, 8, 64, 8), 1).snapshot();

        world.getChunkAt(1, 0);

        assertThat(snapshot.count()).isEqualTo(1);
        assertThat(selection.loadedChunksNear(new Location(world, 8, 64, 8), 1).count())
                .isEqualTo(2);
    }

    @Test
    void selectionIsScopedToTheAnchorWorld() {
        World other = server.addSimpleWorld("other-chunks-world");
        Chunk local = world.getChunkAt(0, 0);
        other.getChunkAt(0, 0);

        assertThat(selection.loadedChunksNear(new Location(world, 8, 64, 8), 1).toList())
                .containsExactly(local);
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThatThrownBy(() -> selection.loadedChunksNear(null, 1))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("location");
        assertThatThrownBy(() -> selection.loadedChunksNear(new Location(null, 0, 0, 0), 1))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("location.world");
        assertThatThrownBy(() -> selection.loadedChunksNear(new Location(world, 0, 0, 0), -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("radius");
    }
}
