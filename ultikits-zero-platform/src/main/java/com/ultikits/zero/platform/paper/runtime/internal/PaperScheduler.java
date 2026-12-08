package com.ultikits.zero.platform.paper.runtime.internal;

import com.ultikits.zero.game.runtime.Scheduler;
import com.ultikits.zero.game.runtime.Ticks;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;

/** Paper implementation of the public scheduler. */
public final class PaperScheduler implements Scheduler {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final RuntimeBackend backend;

    public PaperScheduler(RuntimeBackend backend) {
        this.backend = Objects.requireNonNull(backend, "backend");
    }

    @Override
    public TaskHandle runLater(Ticks delay, Runnable action) {
        Objects.requireNonNull(delay, "delay");
        Objects.requireNonNull(action, "action");
        return backend.schedule(delay.value(), 0, false, action);
    }

    @Override
    public TaskHandle runRepeating(Ticks delay, Ticks period, Consumer<TaskHandle> action) {
        Objects.requireNonNull(delay, "delay");
        Objects.requireNonNull(period, "period");
        Objects.requireNonNull(action, "action");
        if (period.value() <= 0) {
            throw new IllegalArgumentException("A repeating period must be positive");
        }
        MutableTaskHandle handle = new MutableTaskHandle();
        TaskHandle scheduled =
                backend.schedule(
                        delay.value(),
                        period.value(),
                        false,
                        () -> {
                            if (handle.isCancelled()) {
                                return;
                            }
                            try {
                                action.accept(handle);
                            } catch (RuntimeException failure) {
                                backend.logger()
                                        .log(
                                                Level.WARNING,
                                                PREFIX + "scheduled action failed",
                                                failure);
                            }
                        });
        handle.attach(scheduled);
        return handle;
    }

    @Override
    public TaskHandle runAsync(Runnable action) {
        Objects.requireNonNull(action, "action");
        return backend.schedule(0, 0, true, action);
    }

    @Override
    public TaskHandle runAsyncRepeating(Ticks delay, Ticks period, Consumer<TaskHandle> action) {
        Objects.requireNonNull(delay, "delay");
        Objects.requireNonNull(period, "period");
        Objects.requireNonNull(action, "action");
        if (period.value() <= 0) {
            throw new IllegalArgumentException("A repeating period must be positive");
        }
        MutableTaskHandle handle = new MutableTaskHandle();
        TaskHandle scheduled =
                backend.schedule(
                        delay.value(),
                        period.value(),
                        true,
                        () -> {
                            if (handle.isCancelled()) {
                                return;
                            }
                            try {
                                action.accept(handle);
                            } catch (RuntimeException failure) {
                                backend.logger()
                                        .log(
                                                Level.WARNING,
                                                PREFIX + "asynchronous action failed",
                                                failure);
                            }
                        });
        handle.attach(scheduled);
        return handle;
    }

    @Override
    public void sync(Runnable action) {
        Objects.requireNonNull(action, "action");
        backend.schedule(0, 0, false, action);
    }

    private static final class MutableTaskHandle implements TaskHandle {

        private volatile TaskHandle delegate;
        private volatile boolean cancelled;

        private void attach(TaskHandle taskHandle) {
            this.delegate = taskHandle;
            if (cancelled) {
                taskHandle.cancel();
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
}
