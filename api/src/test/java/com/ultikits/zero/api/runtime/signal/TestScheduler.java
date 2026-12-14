package com.ultikits.zero.api.runtime.signal;

import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.Ticks;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.Consumer;

/** A deterministic scheduler double used by the async-signal tests. */
final class TestScheduler implements Scheduler {

    private static final TaskHandle HANDLE =
            new TaskHandle() {
                @Override
                public void cancel() {}

                @Override
                public boolean isCancelled() {
                    return false;
                }
            };

    private final Deque<Runnable> asynchronous = new ArrayDeque<>();
    private final Deque<Runnable> global = new ArrayDeque<>();
    private boolean closed;

    @Override
    public TaskHandle runLater(Ticks delay, Runnable action) {
        global.add(Objects.requireNonNull(action, "action"));
        return HANDLE;
    }

    @Override
    public TaskHandle runRepeating(Ticks delay, Ticks period, Consumer<TaskHandle> action) {
        throw new UnsupportedOperationException("the signal API never schedules a repetition");
    }

    @Override
    public TaskHandle runAsync(Runnable action) {
        asynchronous.add(Objects.requireNonNull(action, "action"));
        return HANDLE;
    }

    @Override
    public TaskHandle runAsyncRepeating(Ticks delay, Ticks period, Consumer<TaskHandle> action) {
        throw new UnsupportedOperationException("the signal API never schedules a repetition");
    }

    @Override
    public TaskHandle sync(Runnable action) {
        if (closed) {
            throw new ZeroException(ErrorCode.LIFECYCLE_CLOSED, "the test scheduler is closed");
        }
        global.add(Objects.requireNonNull(action, "action"));
        return HANDLE;
    }

    int asyncPending() {
        return asynchronous.size();
    }

    int globalPending() {
        return global.size();
    }

    void runNextAsync() {
        Runnable task = asynchronous.poll();
        if (task != null) {
            task.run();
        }
    }

    void runGlobal() {
        Runnable task;
        while ((task = global.poll()) != null) {
            task.run();
        }
    }

    void close() {
        closed = true;
    }
}
