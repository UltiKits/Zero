package com.ultikits.zero.api.runtime.signal;

import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.signal.internal.SignalScopeImpl;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * An owner of reactive state: signals, computed values, effects and asynchronous signals, plus the
 * child scopes forked from it.
 *
 * <p>Each {@code Zero} creates its root scope when first requested through {@code Zero.signals()}
 * or constructor injection. Code that owns a shorter-lived group of state, such as one match or one
 * player session, {@link #fork() forks} a child scope and closes it when the group ends. Closing a
 * scope disposes its children first and then its own nodes in reverse creation order. An evaluation
 * may depend on signals in its own scope and its ancestors, including its parent. Dependencies on
 * descendants, siblings or unrelated scopes are rejected. Name a child with {@link #fork(String)}
 * to identify it in failure messages, for example {@code root/cart-7 effect #3}.
 *
 * <p>A scope is {@link AutoCloseable}: a child scope can be used in a try-with-resources block, and
 * a {@code @PlayerCache Map<UUID, SignalScope>} closes every player's scope on quit.
 *
 * <p>Thread affinity: use the global thread for graph operations. State snapshots and {@link
 * #isClosed()} may be read on any thread. The root uses the runtime's global thread check. {@link
 * #create(BooleanSupplier, Consumer)} accepts a guard for tests and embedding.
 *
 * <p>All values are non-null. A write that compares equal to the current value does not invalidate
 * dependents. Computed values are lazy and memoized; effects run immediately and again after every
 * invalidation, synchronously at the end of the outermost write or {@link #batch(Runnable)}.
 *
 * @since 0.7.0
 */
public interface SignalScope extends AutoCloseable {

    /**
     * Creates a scope for tests or embedding. Production code obtains the root scope from the
     * composition root instead of creating one.
     *
     * <p>Thread affinity: any thread; the guard is consulted by every operation that mutates or
     * evaluates the graph, and by scope lifecycle operations.
     *
     * @param isGlobalThread answers whether the calling thread may mutate and evaluate the graph
     * @param failureHandler receives effect and cleanup failures that cannot be thrown to the
     *     writer
     * @return a new root scope
     * @throws NullPointerException if an argument is {@code null}
     */
    static SignalScope create(BooleanSupplier isGlobalThread, Consumer<Throwable> failureHandler) {
        return new SignalScopeImpl(isGlobalThread, failureHandler);
    }

    /**
     * Creates a writable state signal with {@link java.util.Objects#equals(Object, Object)}
     * equality.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param initial the initial value
     * @param <T> the value type
     * @return a new state signal owned by this scope
     * @throws NullPointerException if {@code initial} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4202} off the global
     *     thread, {@code ZERO-4203} after close, or {@code ZERO-4204} during an evaluation
     */
    <T> Signal<T> state(T initial);

    /**
     * Creates a writable state signal with a custom equality rule.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param initial the initial value
     * @param equality returns {@code true} when the two values are equal and no change should be
     *     published
     * @param <T> the value type
     * @return a new state signal owned by this scope
     * @throws NullPointerException if an argument is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #state(Object)}
     */
    <T> Signal<T> state(T initial, BiPredicate<T, T> equality);

    /**
     * Creates a lazy, memoized value derived from other signals. The computation runs on the first
     * read and again after a dependency changed; the result is cached until then. It must be pure:
     * it may read signals and create resources, but writing a signal fails with {@code ZERO-4204}.
     *
     * <p>Resources created by the computation can be released through {@link
     * Ref#onDispose(Runnable)}; they are released before the next computation and when the scope
     * closes.
     *
     * <p>Thread affinity: creation and reads require the server global thread.
     *
     * @param computation the computation
     * @param <T> the value type
     * @return a new computed value owned by this scope
     * @throws NullPointerException if {@code computation} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #state(Object)}
     */
    <T> ReadOnlySignal<T> computed(Function<Ref, T> computation);

    /**
     * Creates an effect. The body runs immediately on the global thread and again after any signal
     * it read changed. Writes performed by the body are settled before the call that caused them
     * returns; a body that keeps invalidating itself is stopped by the update guard and reported.
     *
     * <p>A body may read signals and write other signals. It must not create nodes, close scopes or
     * dispose subscriptions; those operations fail with {@code ZERO-4204}. If the first run throws,
     * the effect is disposed and the failure is rethrown as {@code ZERO-4205}; a later failure is
     * reported to the scope's failure handler and the effect stays subscribed.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param body the effect body
     * @return a handle that disposes the effect
     * @throws NullPointerException if {@code body} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #state(Object)}, plus {@code ZERO-4205} when the first run fails
     */
    Subscription effect(Consumer<Ref> body);

    /**
     * Creates an asynchronous signal. The loader starts immediately on an asynchronous thread and
     * its result is published on the server global thread. The loader must not touch live server
     * state; a loader that throws publishes an {@link AsyncValue.Error}.
     *
     * <p>{@link AsyncSignal#refresh()} supersedes the in-flight load; a superseded or late result
     * is discarded. Closing the scope stops delivery.
     *
     * <p>Thread affinity: creation and {@link AsyncSignal#refresh()} require the server global
     * thread; the loader runs asynchronously.
     *
     * @param scheduler the scheduler used for the asynchronous load and the global delivery
     * @param loader the blocking load, executed on an asynchronous thread
     * @param <T> the value type
     * @return a new asynchronous signal owned by this scope
     * @throws NullPointerException if an argument is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #state(Object)}
     */
    <T> AsyncSignal<T> async(Scheduler scheduler, Supplier<T> loader);

    /**
     * Creates a child scope. The child owns the nodes created from it; closing the child does not
     * affect the parent, and closing the parent closes the children first. A child may read the
     * state and computed values of its ancestors; the reverse direction is rejected.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @return a new child scope
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #state(Object)}
     */
    SignalScope fork();

    /**
     * Creates a named child scope. The name is part of the scope path used in failure messages, for
     * example {@code root/cart-7 effect #3}. Names are not unique and are not used for lookup.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param name the child scope label
     * @return a new child scope
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws IllegalArgumentException if {@code name} is blank
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #state(Object)}
     */
    SignalScope fork(String name);

    /**
     * Runs an action with effect dispatch suspended until the outermost batch ends. Writes inside
     * the batch are visible to reads immediately; observers run once at the end. Nested batches
     * join the outermost one.
     *
     * <p>If the action throws, the pending effects still run and the exception is rethrown.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param action the action
     * @throws NullPointerException if {@code action} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #state(Object)}
     */
    void batch(Runnable action);

    /**
     * Registers a callback that runs when this scope closes, after the child scopes and the nodes
     * were disposed. Callbacks run in reverse registration order; disposing the returned
     * subscription removes the callback.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param action the callback
     * @return a handle that removes the callback
     * @throws NullPointerException if {@code action} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with the codes documented on {@link
     *     #state(Object)}
     */
    Subscription onClose(Runnable action);

    /**
     * Closes this scope: child scopes first, then nodes in reverse creation order, then the close
     * callbacks. Cleanup failures are reported to the scope's failure handler with {@code
     * ZERO-4207} and do not stop the remaining work; use {@link #closeWithFailures()} when the
     * caller needs the list. Closing an already closed scope is a no-op.
     *
     * <p>This method satisfies {@link AutoCloseable}, so a child scope can be used in a
     * try-with-resources block.
     *
     * <p>Thread affinity: the server global thread. Must not be called during an evaluation, a
     * batch or effect dispatch.
     *
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-4202} off the global
     *     thread or {@code ZERO-4204} during an evaluation, a batch or effect dispatch
     */
    @Override
    default void close() {
        closeWithFailures();
    }

    /**
     * Closes this scope and returns the cleanup failures. Each failure is also reported to the
     * scope's failure handler, so production code can call {@link #close()} and ignore the list.
     *
     * <p>Thread affinity and failure modes are the same as {@link #close()}.
     *
     * @return the cleanup failures, in the order they happened
     */
    List<Failure> closeWithFailures();

    /**
     * Returns whether the scope has been closed. Safe from any thread.
     *
     * @return {@code true} when closed
     */
    boolean isClosed();

    /**
     * A cleanup failure collected by {@link #closeWithFailures()}.
     *
     * @param location a description of the node or callback that failed
     * @param cause the failure
     * @since 0.7.0
     */
    record Failure(String location, Throwable cause) {}
}
