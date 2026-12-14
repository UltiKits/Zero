package com.ultikits.zero.api.runtime.signal;

/**
 * The evaluation handle passed to a {@link SignalScope#computed(java.util.function.Function)} or
 * {@link SignalScope#effect(java.util.function.Consumer)} body.
 *
 * <p>A reference is valid only for the duration of one evaluation. It records dependencies, so
 * {@link #watch(ReadOnlySignal)} is equivalent to reading the signal during the body, and it owns
 * the cleanup actions of the evaluation. Do not store a {@code Ref} in a field or pass it to
 * another thread; a later call fails with {@code ZERO-4204}.
 *
 * <p>Thread affinity: the server global thread.
 *
 * @since 0.7.0
 */
public interface Ref {

    /**
     * Reads the signal and registers it as a dependency of the current evaluation.
     *
     * <p>Only signals created by the same scope or an ancestor scope are accepted. A parent,
     * sibling or descendant dependency, and a signal implemented outside this library, is rejected:
     * the graph never depends on a node whose lifetime is shorter than its own.
     *
     * @param signal the signal to read
     * @param <T> the value type
     * @return the current value, never {@code null}
     * @throws NullPointerException if {@code signal} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4201} when the signal
     *     belongs to a descendant or sibling scope or is not owned by this library, or {@code
     *     ZERO-4204} when the evaluation has ended
     */
    <T> T watch(ReadOnlySignal<T> signal);

    /**
     * Registers a cleanup action for this evaluation. Cleanups run in reverse registration order
     * before the next evaluation and once when the owning computed value or effect is disposed.
     *
     * <p>A failing cleanup is reported to the scope's failure handler and does not stop the
     * remaining cleanups.
     *
     * @param action the cleanup action
     * @throws NullPointerException if {@code action} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4204} when the
     *     evaluation has ended
     */
    void onDispose(Runnable action);
}
