package com.ultikits.zero.kernel.runtime.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.Diagnostic;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.Scheduled;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

/** Covers literal and provider-bound {@code @Scheduled} declarations and their rescheduling. */
class ScheduledTasksTest {

    @Test
    void literalPeriodIsScheduledOnce() {
        FakeBackend backend = new FakeBackend();

        ScheduledTasks.Schedules schedules =
                ScheduledTasks.register(
                        List.of(new LiteralTask()),
                        backend,
                        new RegistrationLedger(),
                        LOGGER,
                        Map.of());

        assertThat(schedules.size()).isEqualTo(1);
        assertThat(backend.records).hasSize(1);
        FakeBackend.Record record = backend.records.get(0);
        assertThat(record.delay).isEqualTo(5);
        assertThat(record.period).isEqualTo(20);
        assertThat(record.async).isTrue();
    }

    @Test
    void periodKeyResolvesThroughTheProvider() {
        FakeBackend backend = new FakeBackend();
        AtomicInteger period = new AtomicInteger(40);

        ScheduledTasks.Schedules schedules =
                ScheduledTasks.register(
                        List.of(new BoundTask()),
                        backend,
                        new RegistrationLedger(),
                        LOGGER,
                        Map.of("demo.period", period::get, "demo.delay", () -> -3));

        assertThat(schedules.size()).isEqualTo(1);
        // A negative delay from a provider is clamped to zero.
        assertThat(backend.records.get(0).delay).isZero();
        assertThat(backend.records.get(0).period).isEqualTo(40);
    }

    @Test
    void unknownKeyFailsActivation() {
        assertThatThrownBy(
                        () ->
                                ScheduledTasks.register(
                                        List.of(new BoundTask()),
                                        new FakeBackend(),
                                        new RegistrationLedger(),
                                        LOGGER,
                                        Map.of()))
                .isInstanceOf(ZeroException.class)
                .hasMessageContaining("demo.period")
                .satisfies(
                        thrown ->
                                assertThat(((ZeroException) thrown).code())
                                        .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT));
    }

    @Test
    void periodAndPeriodKeyCannotBeCombined() {
        assertThatThrownBy(() -> register(new BothSources()))
                .isInstanceOf(ZeroException.class)
                .hasMessageContaining("exactly one of period or periodKey");
    }

    @Test
    void aTaskNeedsAPeriodSource() {
        assertThatThrownBy(() -> register(new NoSource()))
                .isInstanceOf(ZeroException.class)
                .hasMessageContaining("exactly one of period or periodKey");
    }

    @Test
    void aProviderThatResolvesToZeroFailsActivation() {
        assertThatThrownBy(
                        () ->
                                ScheduledTasks.register(
                                        List.of(new BoundTask()),
                                        new FakeBackend(),
                                        new RegistrationLedger(),
                                        LOGGER,
                                        Map.of("demo.period", () -> 0)))
                .isInstanceOf(ZeroException.class)
                .hasMessageContaining("must be positive");
    }

    @Test
    void rescheduleRestartsBoundTasksWithTheNewValue() {
        FakeBackend backend = new FakeBackend();
        AtomicInteger period = new AtomicInteger(20);
        ScheduledTasks.Schedules schedules =
                ScheduledTasks.register(
                        List.of(new BoundTask()),
                        backend,
                        new RegistrationLedger(),
                        LOGGER,
                        Map.of("demo.period", period::get, "demo.delay", () -> 0));

        period.set(60);
        List<Diagnostic> failures = schedules.reschedule();

        assertThat(failures).isEmpty();
        assertThat(backend.records).hasSize(2);
        assertThat(backend.records.get(0).isCancelled()).isTrue();
        assertThat(backend.records.get(1).period).isEqualTo(60);
    }

    @Test
    void rescheduleLeavesLiteralTasksAlone() {
        FakeBackend backend = new FakeBackend();
        ScheduledTasks.Schedules schedules = register(new LiteralTask(), backend);

        schedules.reschedule();

        assertThat(backend.records).hasSize(1);
        assertThat(backend.records.get(0).isCancelled()).isFalse();
    }

    @Test
    void aFailingProviderKeepsThePreviousSchedule() {
        FakeBackend backend = new FakeBackend();
        AtomicInteger value = new AtomicInteger(20);
        ScheduledTasks.Schedules schedules =
                ScheduledTasks.register(
                        List.of(new BoundTask()),
                        backend,
                        new RegistrationLedger(),
                        LOGGER,
                        Map.of(
                                "demo.period",
                                () -> {
                                    if (value.get() < 0) {
                                        throw new IllegalStateException("provider broke");
                                    }
                                    return value.get();
                                },
                                "demo.delay",
                                () -> 0));

        value.set(-1);
        List<Diagnostic> failures = schedules.reschedule();

        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).code()).isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT);
        assertThat(failures.get(0).message()).contains("provider broke");
        assertThat(backend.records).hasSize(1);
        assertThat(backend.records.get(0).isCancelled()).isFalse();
    }

    @Test
    void cancelAllCancelsEveryTask() {
        FakeBackend backend = new FakeBackend();
        ScheduledTasks.Schedules schedules =
                ScheduledTasks.register(
                        List.of(new LiteralTask(), new BoundTask()),
                        backend,
                        new RegistrationLedger(),
                        LOGGER,
                        Map.of("demo.period", () -> 20, "demo.delay", () -> 0));

        schedules.cancelAll();

        assertThat(backend.records).hasSize(2);
        assertThat(backend.records).allMatch(FakeBackend.Record::isCancelled);
        assertThatThrownBy(schedules::reschedule)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        thrown ->
                                assertThat(((ZeroException) thrown).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
    }

    private static ScheduledTasks.Schedules register(Object instance) {
        return register(instance, new FakeBackend());
    }

    private static ScheduledTasks.Schedules register(Object instance, FakeBackend backend) {
        return ScheduledTasks.register(
                List.of(instance),
                backend,
                new RegistrationLedger(),
                LOGGER,
                Map.of("demo.period", () -> 20, "demo.delay", () -> 0));
    }

    private static final Logger LOGGER = Logger.getLogger("ScheduledTasksTest");

    /** A literal declaration. */
    static final class LiteralTask {

        @Scheduled(delay = 5, period = 20, async = true)
        void run() {}
    }

    /** A provider-bound declaration. */
    static final class BoundTask {

        @Scheduled(periodKey = "demo.period", delayKey = "demo.delay")
        void run() {}
    }

    /** An invalid declaration that sets both sources. */
    static final class BothSources {

        @Scheduled(period = 20, periodKey = "demo.period")
        void run() {}
    }

    /** An invalid declaration without any period. */
    static final class NoSource {

        @Scheduled(delay = 1)
        void run() {}
    }

    private static final class FakeBackend implements RuntimeBackend {

        private final List<Record> records = new ArrayList<>();

        @Override
        public Logger logger() {
            return LOGGER;
        }

        @Override
        public boolean isGlobalThread() {
            return true;
        }

        @Override
        public TaskHandle schedule(
                long delayTicks, long periodTicks, boolean async, Runnable action) {
            Record record = new Record(delayTicks, periodTicks, async);
            records.add(record);
            return record;
        }

        @Override
        public void registerListener(Object listener) {}

        @Override
        public void unregisterListener(Object listener) {}

        private static final class Record implements TaskHandle {

            private final long delay;
            private final long period;
            private final boolean async;
            private boolean cancelled;

            private Record(long delay, long period, boolean async) {
                this.delay = delay;
                this.period = period;
                this.async = async;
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
}
