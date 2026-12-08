package com.ultikits.zero.game.data;

import java.util.Objects;

/**
 * Base class for a stored entity. The identifier is assigned by the repository when it is blank on
 * the first save; it is not a {@link Column} and survives schema additions.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for repository
 * operations.
 *
 * @since 0.1.0
 */
public abstract class Entity {

    private String id;

    /** The identifier, or {@code null} before the first save. */
    public final String id() {
        return id;
    }

    /** Sets the identifier; the repository assigns one when it is blank. */
    public final void id(String id) {
        this.id = Objects.requireNonNull(id, "id");
    }
}
