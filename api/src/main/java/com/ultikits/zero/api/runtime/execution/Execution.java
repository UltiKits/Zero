package com.ultikits.zero.api.runtime.execution;

import com.ultikits.zero.api.runtime.selection.Handle;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.function.Consumer;
import org.bukkit.entity.Entity;

/**
 * A pending value produced on an execution context.
 *
 * <p>Register callbacks instead of blocking. {@link #then(Consumer)} runs on the context that
 * produced the value; {@link #thenOn(Executor, Consumer)} and its entity/handle overloads run on a
 * target context. Each registration is independent: registering two callbacks observes the same
 * value, and they are not sequential stages. A callback that throws is reported with {@code
 * ZERO-5006} and does not change the completed execution or skip other callbacks.
 *
 * <p>There is no {@code join()/get()}. An execution that fails without an {@link
 * #onError(Consumer)} handler is still reported with {@code ZERO-5006} (or the original {@code
 * ZeroException} code); the handler adds a reaction, it is not required to make the failure
 * visible. A supplier must return a non-null value; use {@link java.util.Optional} to represent
 * absence.
 *
 * <p>Thread affinity: {@code CALLER} for registration. Callbacks run on the context selected by the
 * method. A target that is retired, offline or absent is skipped; the execution itself still counts
 * as done.
 *
 * @param <T> the value type
 * @since 0.9.0
 */
public interface Execution<T> {

    /**
     * The upstream task. Cancelling is best effort: a supplier that already started is not
     * interrupted, but an execution cancelled before it starts completes as cancelled and skips its
     * success callbacks.
     *
     * @return the task handle owned by the upstream executor
     */
    TaskHandle handle();

    /**
     * Whether the supplier has completed, failed or been cancelled.
     *
     * @return {@code true} when no further completion is possible
     */
    boolean isDone();

    /**
     * Registers a callback on the context that produces the value.
     *
     * @param action the callback
     * @return this execution, for registering further callbacks
     * @throws NullPointerException if {@code action} is {@code null}
     */
    Execution<T> then(Consumer<? super T> action);

    /**
     * Registers a callback on the given target context.
     *
     * @param target the target executor
     * @param action the callback
     * @return this execution, for registering further callbacks
     * @throws NullPointerException if an argument is {@code null}
     */
    Execution<T> thenOn(Executor target, Consumer<? super T> action);

    /**
     * Registers a callback on the context that owns the given entity. The scheduler is captured
     * when the value completes, so a teleport before completion follows the entity. An entity that
     * is removed before completion is skipped.
     *
     * @param target the live entity
     * @param action the callback
     * @return this execution, for registering further callbacks
     * @throws NullPointerException if an argument is {@code null}
     */
    Execution<T> thenOn(Entity target, Consumer<? super T> action);

    /**
     * Registers a callback on the context that owns the referenced object. The handle is resolved
     * on the server global thread at delivery time; an absent target is skipped. This costs one
     * global hand-off; prefer {@link #thenOn(Entity, Consumer)} when the live entity is available.
     *
     * @param target the live handle
     * @param action the callback
     * @return this execution, for registering further callbacks
     * @throws NullPointerException if an argument is {@code null}
     */
    Execution<T> thenOn(Handle<?> target, Consumer<? super T> action);

    /**
     * Registers a failure callback on the context that produces the value. The callback receives
     * the original cause rather than a {@link java.util.concurrent.CompletionException} wrapper. A
     * cancelled execution reports a {@link java.util.concurrent.CancellationException}.
     *
     * @param action the failure callback
     * @return this execution, for registering further callbacks
     * @throws NullPointerException if {@code action} is {@code null}
     */
    Execution<T> onError(Consumer<? super Throwable> action);
}
