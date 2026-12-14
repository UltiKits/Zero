package com.ultikits.zero.api.runtime.signal;

/**
 * A readable reactive value owned by a {@link SignalScope}.
 *
 * <p>{@link #get()} participates in dependency tracking: when it runs on the server global thread
 * during a {@code computed} or {@code effect} evaluation of the owning scope, it registers that
 * evaluation as a dependent. {@link #peek()} performs the same read without registering a
 * dependency, which is useful inside an effect that must not re-run for one particular read.
 *
 * <p>A signal created by {@link SignalScope#state(Object)} may be read from any thread: the read
 * returns the last published value and does not touch the graph. A signal created by {@link
 * SignalScope#computed(java.util.function.Function)} is evaluated lazily and must be read on the
 * server global thread. Values should be immutable; a mutable value must be replaced through {@link
 * Signal#set(Object)} for a change to be observed.
 *
 * <p>Implementations are created by a {@link SignalScope}; this interface is not intended to be
 * implemented by plugin code. A signal is disposed when its scope closes and throws a {@link
 * com.ultikits.zero.kernel.runtime.ZeroException} with {@code ZERO-4203} afterwards.
 *
 * @param <T> value type
 * @since 0.7.0
 */
public interface ReadOnlySignal<T> {

    /**
     * Returns the current value and registers a dependency when called during an evaluation of the
     * owning scope.
     *
     * <p>Thread affinity: the server global thread for a computed signal; any thread for a state
     * signal, where the last published value is returned.
     *
     * @return the current value, never {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4202} when a computed
     *     signal is read off the global thread, or {@code ZERO-4203} when the signal has been
     *     disposed
     */
    T get();

    /**
     * Returns the current value without registering a dependency.
     *
     * <p>Thread affinity and failure modes are the same as {@link #get()}.
     *
     * @return the current value, never {@code null}
     */
    T peek();
}
