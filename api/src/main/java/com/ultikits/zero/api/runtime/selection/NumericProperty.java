package com.ultikits.zero.api.runtime.selection;

import java.util.OptionalDouble;

/**
 * A live, mutable view of one numeric property of a handle target.
 *
 * <p>Accessor objects are cheap views; they do not capture the value. Every method resolves the
 * owning handle's target again and therefore requires the server global thread.
 *
 * @since 0.6.0
 */
public interface NumericProperty {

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
    double get();

    /**
     * Writes the current value.
     *
     * @param value new value
     * @throws IllegalArgumentException if {@code value} is NaN or infinite, or the server rejects
     *     the value
     * @throws java.util.NoSuchElementException if the owning handle target is absent
     */
    void set(double value);

    /**
     * Returns the current value as an optional.
     *
     * @return the current value, or an empty optional when the target is absent
     */
    OptionalDouble toOptional();
}
