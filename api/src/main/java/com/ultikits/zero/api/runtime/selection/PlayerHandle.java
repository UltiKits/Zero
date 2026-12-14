package com.ultikits.zero.api.runtime.selection;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * A live reference to one player, resolved by UUID.
 *
 * <p>Usage:
 *
 * <pre>{@code
 * PlayerHandle player = zero.selection().player(uuid);
 * if (player.isPresent()) {
 *     player.name().get();
 *     player.health().set(20);
 *     player.teleport(destination);
 * }
 * }</pre>
 *
 * <p>All methods except {@link #uuid()} and obtaining an accessor object require the server global
 * thread. Accessors resolve the current online player on every read or write.
 *
 * @since 0.6.0
 */
public interface PlayerHandle extends Handle<Player> {

    /**
     * Returns the stable player identifier.
     *
     * @return the player UUID
     */
    UUID uuid();

    /**
     * Returns a read-only view of the player's current name.
     *
     * @return the name accessor
     */
    ReadOnlyProperty<String> name();

    /**
     * Returns a view of the player's current health.
     *
     * <p>{@link NumericProperty#set(double)} delegates range validation to Bukkit's {@link
     * Player#setHealth(double)}; NaN and infinite values are rejected by this API before the server
     * is touched.
     *
     * @return the health accessor
     */
    NumericProperty health();

    /**
     * Returns a read-only view of the player's current location. Each read returns a copy.
     *
     * @return the location accessor
     */
    ReadOnlyProperty<Location> location();

    /**
     * Teleports the player to the destination.
     *
     * @param destination target location; its world must not be {@code null}
     * @return the result reported by Bukkit's {@link Player#teleport(Location)}
     * @throws NullPointerException if {@code destination} or its world is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if the call is
     *     not on the server global thread
     * @throws java.util.NoSuchElementException if the player is not online
     */
    boolean teleport(Location destination);
}
