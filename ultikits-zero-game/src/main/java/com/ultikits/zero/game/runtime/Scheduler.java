package com.ultikits.zero.game.runtime;

import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.function.Consumer;

/**
 * Schedules work on the server. Tasks are owned by the {@code Zero} instance that created them and
 * are cancelled when it closes; no Bukkit task id is exposed.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} for the
 * scheduling methods; the executed action runs on the requested thread.
 *
 * @since 0.1.0
 */
public interface Scheduler {

    /** Runs the action once after the delay on the global thread. */
    TaskHandle runLater(Ticks delay, Runnable action);

    /**
     * Runs the action repeatedly on the global thread. The action receives its own handle so it can
     * stop itself; the period must be positive.
     */
    TaskHandle runRepeating(Ticks delay, Ticks period, Consumer<TaskHandle> action);

    /** Runs the action once on an asynchronous thread. */
    TaskHandle runAsync(Runnable action);

    /** Runs the action repeatedly on an asynchronous thread; the period must be positive. */
    TaskHandle runAsyncRepeating(Ticks delay, Ticks period, Consumer<TaskHandle> action);

    /** Schedules a global-thread action as soon as possible and returns its handle. */
    TaskHandle sync(Runnable action);
}
