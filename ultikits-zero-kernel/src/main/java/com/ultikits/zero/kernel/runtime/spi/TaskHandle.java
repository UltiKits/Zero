package com.ultikits.zero.kernel.runtime.spi;

/**
 * A handle to a scheduled task. Cancelling is idempotent; a cancelled task never runs again.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} for {@link
 * #cancel()} and {@link #isCancelled()}.
 *
 * @since 0.1.0
 */
public interface TaskHandle {

    /** Cancels the task. Idempotent. */
    void cancel();

    /** Whether the task has been cancelled or has already finished. */
    boolean isCancelled();
}
