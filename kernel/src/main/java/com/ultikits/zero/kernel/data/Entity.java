package com.ultikits.zero.kernel.data;

import java.util.Objects;

/**
 * Base class for a stored entity. The identifier type is the entity's choice: {@link String} for
 * UUID-style identifiers or {@link Long} for the single-node JSON auto-increment identifiers.
 *
 * <p>The identifier is assigned by the repository when it is {@code null} (or blank for a {@link
 * String}) on the first save; it is not a {@link Column} and survives schema additions.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for repository
 * operations.
 *
 * @param <ID> the identifier type, {@link String} or {@link Long}
 * @since 0.1.0
 */
public abstract class Entity<ID> {

    private ID id;

    /** The identifier, or {@code null} before the first save. */
    public final ID id() {
        return id;
    }

    /**
     * Sets the identifier. The repository assigns one when the entity has no identifier; callers
     * normally do not set it themselves.
     */
    public final void id(ID id) {
        this.id = Objects.requireNonNull(id, "id");
    }
}
