package com.ultikits.zero.api.runtime.selection;

import java.util.Optional;

/**
 * A read-only, live view of one property of a handle target.
 *
 * <p>Accessor objects are cheap views; they do not capture the value. Every method resolves the
 * owning handle's target again and therefore requires the server global thread.
 *
 * @param <T> property value type
 * @since 0.6.0
 */
public interface ReadOnlyProperty<T> {

    /**
     * Returns whether the owning handle target currently exists.
     *
     * @return {@code true} when the target is present
     */
    boolean isPresent();

    /**
     * Returns the current value.
     *
     * @return the current value
     * @throws java.util.NoSuchElementException if the owning handle target is absent
     */
    T get();

    /**
     * Returns the current value as an optional.
     *
     * @return the current value, or an empty optional when the target is absent
     */
    Optional<T> toOptional();
}
