package com.ultikits.zero.api.runtime.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.Ticks;
import com.ultikits.zero.api.runtime.listener.internal.TemporaryListeners;
import com.ultikits.zero.api.runtime.spi.ListenerRegistrar;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The builder contract, filtering, auto-unregister, expiry and lifecycle of temporary listeners.
 */
class TemporaryListenersTest {

    private final boolean[] global = {true};
    private final CapturingHandler logs = new CapturingHandler();
    private RecordingRegistrar registrar;
    private ManualScheduler scheduler;
    private TemporaryListeners registry;

    @BeforeEach
    void setUp() {
        registrar = new RecordingRegistrar();
        scheduler = new ManualScheduler();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(logs);
        registry = TemporaryListeners.create(registrar, scheduler, () -> global[0], logger);
    }

    @Test
    void buildRequiresAHandler() {
        assertThatThrownBy(() -> registry.builder(ProbeEvent.class).build())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("eventHandler");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void nonEventClassesAreRejected() {
        assertThatThrownBy(() -> registry.builder((Class) String.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not a server event");
        assertThat(registrar.calls).isEmpty();
    }

    @Test
    void registerForwardsThePriorityAndTheCancelledPolicy() {
        registry.builder(ProbeEvent.class)
                .priority(EventPriority.HIGH)
                .ignoreCancelled(true)
                .eventHandler(event -> false)
                .build()
                .register();

        assertThat(registrar.calls).hasSize(1);
        assertThat(registrar.calls.get(0).priority).isEqualTo(EventPriority.HIGH);
        assertThat(registrar.calls.get(0).ignoreCancelled).isTrue();
    }

    @Test
    void aRejectedFilterSkipsTheHandlerAndKeepsTheListener() {
        int[] handled = {0};
        ZeroListener listener =
                registry.builder(ProbeEvent.class)
                        .filter(event -> false)
                        .eventHandler(
                                event -> {
                                    handled[0]++;
                                    return true;
                                })
                        .build();
        listener.register();

        for (int index = 0; index < 3; index++) {
            registrar.fire(new ProbeEvent());
        }

        assertThat(handled[0]).isZero();
        assertThat(listener.isRegistered()).isTrue();
    }

    @Test
    void returningTrueUnregistersAndReturningFalseKeepsListening() {
        int[] handled = {0};
        ZeroListener once =
                registry.builder(ProbeEvent.class)
                        .eventHandler(
                                event -> {
                                    handled[0]++;
                                    return true;
                                })
                        .build();
        once.register();
        registrar.fire(new ProbeEvent());
        registrar.fire(new ProbeEvent());

        assertThat(handled[0]).isEqualTo(1);
        assertThat(once.isRegistered()).isFalse();
        assertThat(registrar.activeCount()).isZero();

        ZeroListener repeat =
                registry.builder(ProbeEvent.class)
                        .eventHandler(
                                event -> {
                                    handled[0]++;
                                    return false;
                                })
                        .build();
        repeat.register();
        registrar.fire(new ProbeEvent());
        registrar.fire(new ProbeEvent());

        assertThat(handled[0]).isEqualTo(3);
        assertThat(repeat.isRegistered()).isTrue();
    }

    @Test
    void registerIsIdempotentAndUnregisterIsReusable() {
        ZeroListener listener =
                registry.builder(ProbeEvent.class).eventHandler(event -> false).build();

        listener.register();
        listener.register();
        assertThat(registrar.calls).hasSize(1);

        listener.unregister();
        listener.unregister();
        assertThat(listener.isRegistered()).isFalse();
        assertThat(registrar.activeCount()).isZero();

        listener.register();
        assertThat(registrar.calls).hasSize(2);
        assertThat(listener.isRegistered()).isTrue();
    }

    @Test
    void registrationOffTheGlobalThreadFails() {
        ZeroListener listener =
                registry.builder(ProbeEvent.class).eventHandler(event -> false).build();
        global[0] = false;

        assertThatThrownBy(listener::register)
                .isInstanceOfSatisfying(
                        ZeroException.class,
                        failure ->
                                assertThat(failure.code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_OFF_THREAD));
        assertThat(registrar.calls).isEmpty();
    }

    @Test
    void registrationAfterCloseFails() {
        ZeroListener listener =
                registry.builder(ProbeEvent.class).eventHandler(event -> false).build();
        registry.close();

        assertThatThrownBy(listener::register)
                .isInstanceOfSatisfying(
                        ZeroException.class,
                        failure ->
                                assertThat(failure.code()).isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
        assertThatThrownBy(() -> registry.builder(ProbeEvent.class))
                .isInstanceOfSatisfying(
                        ZeroException.class,
                        failure ->
                                assertThat(failure.code()).isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
    }

    @Test
    void closeUnregistersEveryActiveListener() {
        ZeroListener first =
                registry.builder(ProbeEvent.class).eventHandler(event -> false).build();
        ZeroListener second =
                registry.builder(ProbeEvent.class).eventHandler(event -> false).build();
        first.register();
        second.register();
        assertThat(registrar.activeCount()).isEqualTo(2);

        registry.close();

        assertThat(first.isRegistered()).isFalse();
        assertThat(second.isRegistered()).isFalse();
        assertThat(registrar.activeCount()).isZero();
    }

    @Test
    void filterAndHandlerFailuresAreLoggedWithoutUnregistering() {
        int[] handled = {0};
        ZeroListener listener =
                registry.builder(ProbeEvent.class)
                        .filter(
                                event -> {
                                    throw new IllegalStateException("filter boom");
                                })
                        .eventHandler(
                                event -> {
                                    handled[0]++;
                                    return false;
                                })
                        .build();
        listener.register();
        registrar.fire(new ProbeEvent());

        assertThat(handled[0]).isZero();
        assertThat(listener.isRegistered()).isTrue();
        assertThat(logs.messages()).anyMatch(message -> message.contains("filter failed"));

        ZeroListener failingHandler =
                registry.builder(ProbeEvent.class)
                        .eventHandler(
                                event -> {
                                    throw new IllegalStateException("handler boom");
                                })
                        .build();
        failingHandler.register();
        registrar.fire(new ProbeEvent());

        assertThat(failingHandler.isRegistered()).isTrue();
        assertThat(logs.messages()).anyMatch(message -> message.contains("handler failed"));
    }

    @Test
    void expiryUnregistersTheListenerAndUnregisterCancelsTheTimer() {
        ZeroListener expiring =
                registry.builder(ProbeEvent.class)
                        .expiresAfter(Ticks.of(20))
                        .eventHandler(event -> false)
                        .build();
        expiring.register();
        assertThat(scheduler.pending()).isEqualTo(1);

        scheduler.runNext();

        assertThat(expiring.isRegistered()).isFalse();
        assertThat(registrar.activeCount()).isZero();

        ZeroListener cancelled =
                registry.builder(ProbeEvent.class)
                        .expiresAfter(Ticks.of(20))
                        .eventHandler(event -> false)
                        .build();
        cancelled.register();
        TaskHandle timer = scheduler.last();
        cancelled.unregister();

        assertThat(timer.isCancelled()).isTrue();
        assertThat(cancelled.isRegistered()).isFalse();
    }

    @Test
    void aFailingRemovalDuringDispatchIsLoggedInsteadOfThrown() {
        RecordingRegistrar failing =
                new RecordingRegistrar() {
                    @Override
                    public Registration register(
                            Class<? extends Event> eventType,
                            EventPriority priority,
                            boolean ignoreCancelled,
                            Consumer<Event> executor) {
                        super.register(eventType, priority, ignoreCancelled, executor);
                        return () -> {
                            throw new IllegalStateException("unregister boom");
                        };
                    }
                };
        TemporaryListeners guarded =
                TemporaryListeners.create(
                        failing, scheduler, () -> true, Logger.getAnonymousLogger());
        ZeroListener listener =
                guarded.builder(ProbeEvent.class).eventHandler(event -> true).build();
        listener.register();

        assertThatCode(() -> failing.fire(new ProbeEvent())).doesNotThrowAnyException();
        assertThat(listener.isRegistered()).isFalse();
    }

    @Test
    void listenBuildsAndRegistersInOneStep() {
        ZeroListener listener = registry.builder(ProbeEvent.class).listen(event -> true);

        assertThat(listener.isRegistered()).isTrue();
        assertThat(registrar.calls).hasSize(1);
    }

    /** A minimal synchronous event with the handler list the server requires. */
    static final class ProbeEvent extends Event {

        private static final HandlerList HANDLERS = new HandlerList();

        ProbeEvent() {
            super(false);
        }

        @Override
        public HandlerList getHandlers() {
            return HANDLERS;
        }

        @SuppressWarnings("unused")
        static HandlerList getHandlerList() {
            return HANDLERS;
        }
    }

    /** Records registrations and dispatches events synchronously. */
    private static class RecordingRegistrar implements ListenerRegistrar {

        private final List<Call> calls = new ArrayList<>();

        @Override
        public Registration register(
                Class<? extends Event> eventType,
                EventPriority priority,
                boolean ignoreCancelled,
                Consumer<Event> executor) {
            Call call = new Call(eventType, priority, ignoreCancelled, executor);
            calls.add(call);
            return () -> call.active = false;
        }

        void fire(Event event) {
            for (Call call : List.copyOf(calls)) {
                if (call.active && call.eventType.isInstance(event)) {
                    call.executor.accept(event);
                }
            }
        }

        int activeCount() {
            return (int) calls.stream().filter(call -> call.active).count();
        }

        private static final class Call {

            private final Class<? extends Event> eventType;
            private final EventPriority priority;
            private final boolean ignoreCancelled;
            private final Consumer<Event> executor;
            private boolean active = true;

            private Call(
                    Class<? extends Event> eventType,
                    EventPriority priority,
                    boolean ignoreCancelled,
                    Consumer<Event> executor) {
                this.eventType = eventType;
                this.priority = priority;
                this.ignoreCancelled = ignoreCancelled;
                this.executor = executor;
            }
        }
    }

    /** A scheduler that runs pending expiry actions only when the test asks for it. */
    private static final class ManualScheduler implements Scheduler {

        private final List<Delay> delays = new ArrayList<>();

        @Override
        public TaskHandle runLater(Ticks delay, Runnable action) {
            Delay entry = new Delay(action);
            delays.add(entry);
            return entry;
        }

        @Override
        public TaskHandle runRepeating(Ticks delay, Ticks period, Consumer<TaskHandle> action) {
            throw new UnsupportedOperationException("temporary listeners never repeat");
        }

        @Override
        public TaskHandle runAsync(Runnable action) {
            throw new UnsupportedOperationException("temporary listeners never run asynchronously");
        }

        @Override
        public TaskHandle runAsyncRepeating(
                Ticks delay, Ticks period, Consumer<TaskHandle> action) {
            throw new UnsupportedOperationException("temporary listeners never repeat");
        }

        @Override
        public TaskHandle sync(Runnable action) {
            throw new UnsupportedOperationException("temporary listeners never sync");
        }

        int pending() {
            return (int) delays.stream().filter(entry -> !entry.cancelled).count();
        }

        TaskHandle last() {
            return delays.get(delays.size() - 1);
        }

        void runNext() {
            for (Delay entry : delays) {
                if (!entry.cancelled) {
                    entry.cancelled = true;
                    entry.action.run();
                    return;
                }
            }
        }

        private static final class Delay implements TaskHandle {

            private final Runnable action;
            private boolean cancelled;

            private Delay(Runnable action) {
                this.action = action;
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

    /** Captures the warning records the registry writes. */
    private static final class CapturingHandler extends Handler {

        private final List<LogRecord> records = new ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            records.add(record);
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}

        List<String> messages() {
            return records.stream()
                    .filter(record -> record.getLevel().intValue() >= Level.WARNING.intValue())
                    .map(LogRecord::getMessage)
                    .toList();
        }
    }
}
