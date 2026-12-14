package com.ultikits.zero.bukkit.runtime.execution.internal;

import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

/** Task handles for the Bukkit execution service. */
final class ExecutionTaskHandles {

    private static final TaskHandle NONE =
            new TaskHandle() {
                @Override
                public void cancel() {}

                @Override
                public boolean isCancelled() {
                    return true;
                }
            };

    private ExecutionTaskHandles() {}

    /** A handle for an already-retired or unavailable target. */
    static TaskHandle none() {
        return NONE;
    }

    /** Whether the handle is the shared "nothing was scheduled" sentinel. */
    static boolean isNone(TaskHandle handle) {
        return handle == NONE;
    }

    /** Wraps a Folia/Paper scheduled task. */
    static TaskHandle of(ScheduledTask task) {
        return new ScheduledTaskHandle(task);
    }

    /**
     * A handle that exists before the platform returns the real task. The one-shot scheduler can
     * therefore untrack itself even when the backend runs the action immediately.
     */
    static final class Mutable implements TaskHandle {

        private volatile TaskHandle delegate;
        private volatile boolean cancelled;

        void attach(TaskHandle task) {
            this.delegate = task;
            if (cancelled) {
                task.cancel();
            }
        }

        @Override
        public void cancel() {
            cancelled = true;
            TaskHandle current = delegate;
            if (current != null) {
                current.cancel();
            }
        }

        @Override
        public boolean isCancelled() {
            TaskHandle current = delegate;
            return cancelled || (current != null && current.isCancelled());
        }
    }

    private static final class ScheduledTaskHandle implements TaskHandle {

        private final ScheduledTask task;
        private volatile boolean cancelled;

        private ScheduledTaskHandle(ScheduledTask task) {
            this.task = task;
        }

        @Override
        public void cancel() {
            cancelled = true;
            task.cancel();
        }

        @Override
        public boolean isCancelled() {
            if (cancelled) {
                return true;
            }
            try {
                return task.isCancelled();
            } catch (RuntimeException unsupported) {
                // Some test servers do not implement ScheduledTask#getExecutionState.
                return cancelled;
            }
        }
    }
}
