package com.ultikits.zero.api.runtime.selection;

import java.util.UUID;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

/**
 * The selection entry point: live queries over players, entities and chunks, plus UUID-backed
 * handles.
 *
 * <p>Obtain it from {@link com.ultikits.zero.Zero#selection()} or inject it into a component. Every
 * factory method returns a live selection and may be called from any thread; terminal operations on
 * a live selection require the server global thread. Use {@link Selection#snapshot()} there when
 * the result is needed later from another thread.
 *
 * <p>Queries never include offline players and never load a chunk as a side effect. The ordering of
 * each query is documented on its method so that {@link Selection#limit(int)} is deterministic.
 *
 * <p>This interface is implemented by the platform; it is not intended to be implemented by plugin
 * code.
 *
 * @since 0.6.0
 */
public interface SelectionService {

    /**
     * Selects every player currently online, ordered by name (case-insensitive) and then by UUID.
     *
     * @return a live selection of online players
     */
    LiveSelection<Player> onlinePlayers();

    /**
     * Selects online players inside a sphere around the given location, nearest first.
     *
     * <p>Only players in the same world as the location are considered. The radius is a
     * three-dimensional distance; zero selects players at exactly the anchor position. The location
     * is copied when this method is called, so later mutation of the argument does not change the
     * selection. Ties are resolved by UUID.
     *
     * @param anchor anchor location; it must have a world
     * @param radius non-negative, finite radius
     * @return a live selection in distance order
     * @throws NullPointerException if {@code anchor} or its world is {@code null}
     * @throws IllegalArgumentException if {@code radius} is negative, NaN or infinite
     */
    LiveSelection<Player> playersNear(Location anchor, double radius);

    /**
     * Selects online players that currently have the given permission, ordered by name and UUID.
     *
     * @param permission permission node
     * @return a live selection of matching players
     * @throws NullPointerException if {@code permission} is {@code null}
     * @throws IllegalArgumentException if {@code permission} is blank
     */
    LiveSelection<Player> playersWithPermission(String permission);

    /**
     * Selects entities inside a sphere around the given location, nearest first.
     *
     * <p>Only entities in the same world as the location are considered, and players are included
     * because they are entities in Bukkit. The radius is a three-dimensional distance; zero selects
     * entities at exactly the anchor position. The location is copied when this method is called.
     * Ties are resolved by UUID.
     *
     * @param anchor anchor location; it must have a world
     * @param radius non-negative, finite radius
     * @return a live selection in distance order
     * @throws NullPointerException if {@code anchor} or its world is {@code null}
     * @throws IllegalArgumentException if {@code radius} is negative, NaN or infinite
     */
    LiveSelection<Entity> entitiesNear(Location anchor, double radius);

    /**
     * Selects entities of one type across every loaded world, in UUID order.
     *
     * @param type entity type
     * @return a live selection of matching entities
     * @throws NullPointerException if {@code type} is {@code null}
     */
    LiveSelection<Entity> entitiesOfType(EntityType type);

    /**
     * Selects all entities in one world, in UUID order.
     *
     * @param world loaded world
     * @return a live selection of the world's entities
     * @throws NullPointerException if {@code world} is {@code null}
     */
    LiveSelection<Entity> entitiesInWorld(World world);

    /**
     * Selects loaded chunks inside a square (Chebyshev) radius around the location's chunk.
     *
     * <p>Only chunks in the location's world are considered and a query never loads a chunk as a
     * side effect. Radius zero selects the containing chunk. The center chunk is copied when this
     * method is called. Results are ordered by squared chunk-coordinate distance from the center,
     * then by X and Z.
     *
     * @param anchor anchor location; it must have a world
     * @param radius non-negative chunk radius
     * @return a live selection of loaded chunks
     * @throws NullPointerException if {@code anchor} or its world is {@code null}
     * @throws IllegalArgumentException if {@code radius} is negative
     */
    LiveSelection<Chunk> loadedChunksNear(Location anchor, int radius);

    /**
     * Returns a live handle for one player UUID. The handle is never {@code null}; it reports
     * itself absent while the player is offline.
     *
     * @param uuid player UUID
     * @return a live player handle
     * @throws NullPointerException if {@code uuid} is {@code null}
     */
    PlayerHandle player(UUID uuid);

    /**
     * Returns a live handle for one entity UUID. The handle is never {@code null}; it reports
     * itself absent while the entity is not loaded.
     *
     * @param uuid entity UUID
     * @return a live entity handle
     * @throws NullPointerException if {@code uuid} is {@code null}
     */
    EntityHandle entity(UUID uuid);
}
