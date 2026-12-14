package com.ultikits.zero.api.runtime.signal;

import java.util.function.UnaryOperator;

/**
 * Writable reactive state owned by a {@link SignalScope}.
 *
 * <p>A write that compares equal under the signal's equality rule has no effect. Other writes
 * replace the current value and invalidate dependent computations and effects. Reads return the
 * published value by reference, so prefer immutable values.
 *
 * <p>Thread affinity: {@link #set(Object)} and {@link #update(UnaryOperator)} require the server
 * global thread and fail with {@code ZERO-4202} otherwise. State reads through {@link #get()} and
 * {@link #peek()} and obtaining the {@link #asReadOnly()} view are safe on any thread.
 *
 * @param <T> value type
 * @since 0.7.0
 */
public interface Signal<T> extends ReadOnlySignal<T> {

    /**
     * Replaces the current value.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param value the new value
     * @throws NullPointerException if {@code value} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4202} off the global
     *     thread, {@code ZERO-4203} after disposal, or {@code ZERO-4204} when called while a
     *     computed value is evaluating
     */
    void set(T value);

    /**
     * Computes the next value and {@linkplain #set(Object) sets} it. When the computed value equals
     * the current value, no dependent is invalidated.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param update the update function, applied to the current value
     * @throws NullPointerException if {@code update} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #set(Object)}
     */
    void update(UnaryOperator<T> update);

    /**
     * Returns a view that exposes only the read operations of this signal. The view is backed by
     * the same node, so writes through the original signal are visible through the view.
     *
     * <p>Thread affinity: any thread.
     *
     * @return a read-only view of this signal
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4203} after disposal
     */
    ReadOnlySignal<T> asReadOnly();
}
