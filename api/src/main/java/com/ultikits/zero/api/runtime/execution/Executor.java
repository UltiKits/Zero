package com.ultikits.zero.api.runtime.execution;

import com.ultikits.zero.api.runtime.Ticks;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.function.Supplier;

/**
 * One execution context: the server main thread, the Folia global region, a chunk-owned region, an
 * entity-owned region or an asynchronous worker pool.
 *
 * <p>Obtain an executor from {@link ExecutionService} rather than constructing one. On Paper every
 * synchronous context maps to the main thread. On Folia {@code region(...)} and {@code entity(...)}
 * run on the region that owns the chunk or entity, and that ownership can change while a task is
 * queued.
 *
 * <p>{@link #execute(Runnable)} and {@link #executeLater(Ticks, Runnable)} always queue the action;
 * they never run it inline, even when {@link #isCurrent()} is true. This keeps the event/command
 * boundary and the next-tick ordering explicit. {@link #isCurrent()} answers whether the calling
 * thread currently owns this context; it is not a substitute for the executor.
 *
 * <p>Thread affinity: {@code CALLER} for scheduling. The action runs on the represented context.
 * The {@code async()} executor has no single owning thread, so its {@link #isCurrent()} always
 * returns {@code false}.
 *
 * @since 0.9.0
 */
public interface Executor {

    /**
     * Schedules the action as soon as this context can run it. The action runs on the next tick for
     * a tick-bound context. A retired entity or an unavailable region skips the action.
     *
     * @param action the action to run
     * @return a handle that cancels the queued work
     * @throws NullPointerException if {@code action} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5002} after the
     *     owning {@code Zero} closed, or with {@code ZERO-5006} when a region target cannot be
     *     resolved
     */
    TaskHandle execute(Runnable action);

    /**
     * Schedules the action after the delay on this context. A zero delay has the same meaning as
     * {@link #execute(Runnable)}.
     *
     * @param delay the delay in ticks
     * @param action the action to run
     * @return a handle that cancels the queued work
     * @throws NullPointerException if an argument is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5002} after close or
     *     with {@code ZERO-5006} when a region target cannot be resolved
     */
    TaskHandle executeLater(Ticks delay, Runnable action);

    /**
     * Schedules a value-producing action and returns its non-blocking result chain. A supplier that
     * throws fails the execution; a supplier that returns {@code null} fails it with a {@link
     * NullPointerException}. Return an {@link java.util.Optional} to represent an absent value. A
     * retired entity or unavailable target returns an execution that is already cancelled; success
     * callbacks are skipped.
     *
     * @param supplier the value producer, run on this context
     * @param <T> the result type
     * @return the pending result
     * @throws NullPointerException if {@code supplier} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5002} after close or
     *     with {@code ZERO-5006} when a region target cannot be resolved
     */
    <T> Execution<T> submit(Supplier<? extends T> supplier);

    /**
     * Whether the calling thread currently owns this context. On Paper the synchronous contexts
     * report {@code true} on the main thread; on Folia each region reports only on its own tick
     * thread. {@code async()} always reports {@code false} because worker threads do not form one
     * owned context.
     *
     * <p>This is an informational query. {@link #execute(Runnable)} still queues; it never runs
     * inline when this method returns {@code true}.
     *
     * @return {@code true} when the calling thread owns this context
     */
    boolean isCurrent();

    /**
     * A short description for diagnostics, for example {@code global}, {@code async}, {@code
     * region(world=world, chunkX=0, chunkZ=0)} or {@code entity(<uuid>)}.
     *
     * @return the diagnostic description
     */
    String description();
}
