package com.ultikits.zero.bukkit.runtime.selection.internal;

import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.selection.EntityHandle;
import com.ultikits.zero.api.runtime.selection.LiveSelection;
import com.ultikits.zero.api.runtime.selection.PlayerHandle;
import com.ultikits.zero.api.runtime.selection.SelectionService;
import com.ultikits.zero.api.runtime.selection.internal.LiveSelectionImpl;
import com.ultikits.zero.bukkit.runtime.execution.internal.BukkitExecutionService;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The Bukkit selection service: live player, entity and chunk queries with deterministic ordering.
 *
 * <p>Implementation package. It is public so the Paper platform can construct it; it is not part of
 * the public contract.
 */
public final class BukkitSelectionService implements SelectionService {

    private static final Comparator<Player> NAME_ORDER =
            Comparator.comparing((Player player) -> player.getName().toLowerCase(Locale.ROOT))
                    .thenComparing(Player::getUniqueId);

    private static final Comparator<Entity> UUID_ORDER = Comparator.comparing(Entity::getUniqueId);

    /**
     * Beyond the maximum world-border extent every same-world entity is inside the sphere, so
     * scanning is both correct and safer than building an overflowing bounding box.
     */
    private static final double MAX_SPATIAL_RADIUS = 30_000_000.0;

    private final Server server;
    private final RuntimeBackend runtime;
    private final ExecutionService executions;
    private final Runnable guard = this::requireGlobalThread;

    /**
     * Creates the service for one plugin with a private execution service. This overload exists for
     * tests and classpath checks; the platform passes its shared service.
     *
     * @param plugin the host plugin; its server is queried
     * @param runtime the runtime port used for the global-thread check
     */
    public BukkitSelectionService(JavaPlugin plugin, RuntimeBackend runtime) {
        this(plugin, runtime, new BukkitExecutionService(plugin, runtime));
    }

    /**
     * Creates the service for one plugin.
     *
     * @param plugin the host plugin; its server is queried
     * @param runtime the runtime port used for the global-thread check
     * @param executions the execution service used by {@code Handle#execute}
     */
    public BukkitSelectionService(
            JavaPlugin plugin, RuntimeBackend runtime, ExecutionService executions) {
        this.server = Objects.requireNonNull(plugin, "plugin").getServer();
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.executions = Objects.requireNonNull(executions, "executions");
    }

    @Override
    public LiveSelection<Player> onlinePlayers() {
        return new LiveSelectionImpl<>(this::queryOnline, guard);
    }

    @Override
    public LiveSelection<Player> playersNear(Location anchor, double radius) {
        SelectionSupport.requireRadius(radius);
        SelectionSupport.SpatialAnchor captured = SelectionSupport.SpatialAnchor.of(anchor);
        return new LiveSelectionImpl<>(() -> queryPlayersNear(captured, radius), guard);
    }

    @Override
    public LiveSelection<Player> playersWithPermission(String permission) {
        String node = SelectionSupport.requirePermission(permission);
        return new LiveSelectionImpl<>(() -> queryPermission(node), guard);
    }

    @Override
    public LiveSelection<Entity> entitiesNear(Location anchor, double radius) {
        SelectionSupport.requireRadius(radius);
        SelectionSupport.SpatialAnchor captured = SelectionSupport.SpatialAnchor.of(anchor);
        return new LiveSelectionImpl<>(() -> queryEntitiesNear(captured, radius), guard);
    }

    @Override
    public LiveSelection<Entity> entitiesOfType(EntityType type) {
        Objects.requireNonNull(type, "type");
        return new LiveSelectionImpl<>(() -> queryType(type), guard);
    }

    @Override
    public LiveSelection<Entity> entitiesInWorld(World world) {
        Objects.requireNonNull(world, "world");
        return new LiveSelectionImpl<>(() -> queryWorld(world), guard);
    }

    @Override
    public LiveSelection<Chunk> loadedChunksNear(Location anchor, int radius) {
        if (radius < 0) {
            throw new IllegalArgumentException("radius must not be negative: " + radius);
        }
        SelectionSupport.ChunkAnchor captured = SelectionSupport.ChunkAnchor.of(anchor);
        return new LiveSelectionImpl<>(() -> queryChunks(captured, radius), guard);
    }

    @Override
    public PlayerHandle player(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        return new PlayerHandleImpl(uuid, server, guard, executions);
    }

    @Override
    public EntityHandle entity(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        return new EntityHandleImpl(uuid, server, guard, executions);
    }

    private void requireGlobalThread() {
        if (server == null || !runtime.isGlobalThread()) {
            throw new ZeroException(
                    ErrorCode.SELECTION_OFF_THREAD,
                    "Selections must be evaluated on the server global thread");
        }
    }

    private List<Player> queryOnline() {
        List<Player> players = new ArrayList<>(server.getOnlinePlayers());
        players.sort(NAME_ORDER);
        return players;
    }

    private List<Player> queryPlayersNear(SelectionSupport.SpatialAnchor anchor, double radius) {
        double limit = radius * radius;
        List<Player> result = new ArrayList<>();
        for (Player player : server.getOnlinePlayers()) {
            if (anchor.sameWorld(player.getWorld())
                    && anchor.distanceSquared(player.getLocation()) <= limit) {
                result.add(player);
            }
        }
        result.sort(playerNearOrder(anchor));
        return result;
    }

    private List<Player> queryPermission(String permission) {
        List<Player> result = new ArrayList<>();
        for (Player player : server.getOnlinePlayers()) {
            if (player.hasPermission(permission)) {
                result.add(player);
            }
        }
        result.sort(NAME_ORDER);
        return result;
    }

    private List<Entity> queryType(EntityType type) {
        List<Entity> result = new ArrayList<>();
        for (World world : server.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity.getType() == type) {
                    result.add(entity);
                }
            }
        }
        result.sort(UUID_ORDER);
        return result;
    }

    private List<Entity> queryWorld(World world) {
        List<Entity> result = new ArrayList<>(world.getEntities());
        result.sort(UUID_ORDER);
        return result;
    }

    private List<Entity> queryEntitiesNear(SelectionSupport.SpatialAnchor anchor, double radius) {
        List<Entity> candidates;
        double expanded = Math.nextUp(radius);
        if (radius == 0.0 || !Double.isFinite(expanded) || expanded > MAX_SPATIAL_RADIUS) {
            candidates = new ArrayList<>();
            for (Entity entity : anchor.world().getEntities()) {
                if (anchor.sameWorld(entity.getWorld())) {
                    candidates.add(entity);
                }
            }
        } else {
            candidates =
                    new ArrayList<>(
                            anchor.world()
                                    .getNearbyEntities(
                                            anchor.toLocation(), expanded, expanded, expanded));
        }

        double limit = radius * radius;
        candidates.removeIf(
                entity ->
                        !anchor.sameWorld(entity.getWorld())
                                || anchor.distanceSquared(entity.getLocation()) > limit);
        candidates.sort(entityNearOrder(anchor));
        return candidates;
    }

    private List<Chunk> queryChunks(SelectionSupport.ChunkAnchor anchor, int radius) {
        List<Chunk> result = new ArrayList<>();
        for (Chunk chunk : anchor.world().getLoadedChunks()) {
            if (anchor.contains(chunk.getX(), chunk.getZ(), radius)) {
                result.add(chunk);
            }
        }
        result.sort(
                (left, right) -> {
                    int byDistance =
                            Long.compare(
                                    anchor.distanceSquared(left.getX(), left.getZ()),
                                    anchor.distanceSquared(right.getX(), right.getZ()));
                    if (byDistance != 0) {
                        return byDistance;
                    }
                    int byX = Integer.compare(left.getX(), right.getX());
                    return byX != 0 ? byX : Integer.compare(left.getZ(), right.getZ());
                });
        return result;
    }

    private static Comparator<Player> playerNearOrder(SelectionSupport.SpatialAnchor anchor) {
        return Comparator.comparingDouble(
                        (Player player) -> anchor.distanceSquared(player.getLocation()))
                .thenComparing(Player::getUniqueId);
    }

    private static Comparator<Entity> entityNearOrder(SelectionSupport.SpatialAnchor anchor) {
        return Comparator.comparingDouble(
                        (Entity entity) -> anchor.distanceSquared(entity.getLocation()))
                .thenComparing(Entity::getUniqueId);
    }
}
