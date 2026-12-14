package com.ultikits.zero.api.runtime.signal;

/**
 * A handle to a registered {@link SignalScope#effect(java.util.function.Consumer) effect} or {@link
 * SignalScope#onClose(Runnable) close callback}.
 *
 * <p>Disposing removes the subscription and runs the cleanup actions recorded by the effect.
 * Disposing twice is a no-op. A disposed subscription is never re-activated.
 *
 * <p>Thread affinity: the server global thread.
 *
 * @since 0.7.0
 */
public interface Subscription {

    /**
     * Disposes the subscription.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4202} off the global
     *     thread, {@code ZERO-4203} after the owning scope was closed, or {@code ZERO-4204} when
     *     called during an evaluation
     */
    void dispose();

    /**
     * Returns whether the subscription has been disposed.
     *
     * <p>Thread affinity: any thread.
     *
     * @return {@code true} when disposed
     */
    boolean isDisposed();
}
