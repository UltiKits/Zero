package com.ultikits.zero.platform.paper.runtime.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.game.runtime.Ticks;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class PaperSchedulerTest {

    private final FakeBackend backend = new FakeBackend();
    private final PaperScheduler scheduler = new PaperScheduler(backend);

    @Test
    void runLaterDelegatesDelayAndThread() {
        scheduler.runLater(Ticks.of(5), () -> {});

        FakeTask task = backend.last();
        assertThat(task.delay).isEqualTo(5);
        assertThat(task.period).isZero();
        assertThat(task.async).isFalse();
    }

    @Test
    void runRepeatingPassesItsOwnHandle() {
        AtomicInteger runs = new AtomicInteger();
        TaskHandle handle =
                scheduler.runRepeating(
                        Ticks.of(1),
                        Ticks.of(20),
                        task -> {
                            runs.incrementAndGet();
                            task.cancel();
                        });

        backend.last().run();
        assertThat(runs).hasValue(1);
        assertThat(handle.isCancelled()).isTrue();
    }

    @Test
    void asyncTasksUseTheAsyncFlag() {
        scheduler.runAsync(() -> {});
        assertThat(backend.last().async).isTrue();

        scheduler.runAsyncRepeating(Ticks.of(1), Ticks.of(20), task -> {});
        assertThat(backend.last().async).isTrue();
    }

    @Test
    void syncSchedulesImmediatelyOnTheGlobalThread() {
        TaskHandle sync = scheduler.sync(() -> {});
        assertThat(sync).isNotNull();
        FakeTask task = backend.last();
        assertThat(task.delay).isZero();
        assertThat(task.async).isFalse();
    }

    @Test
    void closeCancelsOwnedTasksAndRejectsNewWork() {
        TaskHandle later = scheduler.runLater(Ticks.of(5), () -> {});
        TaskHandle repeating = scheduler.runAsyncRepeating(Ticks.of(1), Ticks.of(20), task -> {});
        scheduler.close();

        assertThat(later.isCancelled()).isTrue();
        assertThat(repeating.isCancelled()).isTrue();
        assertThatThrownBy(() -> scheduler.runLater(Ticks.of(1), () -> {}))
                .isInstanceOf(com.ultikits.zero.kernel.runtime.ZeroException.class);
    }

    @Test
    void repeatingPeriodMustBePositive() {
        assertThatThrownBy(() -> scheduler.runRepeating(Ticks.zero(), Ticks.zero(), task -> {}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () -> scheduler.runAsyncRepeating(Ticks.zero(), Ticks.zero(), task -> {}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static final class FakeBackend implements RuntimeBackend {

        private final List<FakeTask> tasks = new ArrayList<>();

        @Override
        public Logger logger() {
            return Logger.getLogger("test");
        }

        @Override
        public boolean isGlobalThread() {
            return true;
        }

        @Override
        public TaskHandle schedule(
                long delayTicks, long periodTicks, boolean async, Runnable action) {
            FakeTask task = new FakeTask(delayTicks, periodTicks, async, action);
            tasks.add(task);
            return task;
        }

        @Override
        public void registerListener(Object listener) {}

        @Override
        public void unregisterListener(Object listener) {}

        private FakeTask last() {
            return tasks.get(tasks.size() - 1);
        }
    }

    private static final class FakeTask implements TaskHandle {

        private final long delay;
        private final long period;
        private final boolean async;
        private final Runnable action;
        private boolean cancelled;

        private FakeTask(long delay, long period, boolean async, Runnable action) {
            this.delay = delay;
            this.period = period;
            this.async = async;
            this.action = action;
        }

        private void run() {
            if (!cancelled) {
                action.run();
            }
        }

        @Override
        public void cancel() {
            cancelled = true;
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }
    }
}
