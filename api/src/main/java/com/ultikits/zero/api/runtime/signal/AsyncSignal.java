package com.ultikits.zero.api.runtime.signal;

/**
 * A read-only signal of an asynchronous load.
 *
 * <p>The initial state is {@link AsyncValue#loading()}; the loader starts when the signal is
 * created. A completion is delivered on the server global thread and replaces the state with {@link
 * AsyncValue#data(Object)} or {@link AsyncValue#error(Throwable)}. Reading the signal is a snapshot
 * read and may happen on any thread, like a state signal.
 *
 * <p>{@link #refresh()} starts a new load. It publishes {@link AsyncValue#loading(Object) a loading
 * state that keeps the previous value}, and discards the result of the load it superseded. Closing
 * the owning scope stops delivery; late results are ignored.
 *
 * <p>Implementations are created by {@link
 * SignalScope#async(com.ultikits.zero.api.runtime.Scheduler, java.util.function.Supplier)}; this
 * interface is not intended to be implemented by plugin code.
 *
 * @param <T> value type
 * @since 0.7.0
 */
public interface AsyncSignal<T> extends ReadOnlySignal<AsyncValue<T>> {

    /**
     * Starts a new load and publishes a loading state that keeps the previous value. A superseded
     * load never publishes its result.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4202} off the global
     *     thread or {@code ZERO-4203} after the owning scope closed
     */
    void refresh();

    /**
     * Returns whether the current state is a loading state.
     *
     * <p>Thread affinity: any thread; the read is a snapshot.
     *
     * @return {@code true} while a load is in flight
     */
    default boolean isLoading() {
        return get().isLoading();
    }
}
