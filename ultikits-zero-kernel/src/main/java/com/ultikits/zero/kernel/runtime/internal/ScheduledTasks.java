package com.ultikits.zero.kernel.runtime.internal;

import com.ultikits.zero.kernel.runtime.Diagnostic;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.Scheduled;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Finds {@link Scheduled} methods on managed instances, validates them and registers one task per
 * method. Literal periods are scheduled once; a {@code periodKey}/{@code delayKey} task resolves
 * its timing through the provider registered with {@code ZeroBuilder.scheduleTicks} and can be
 * rescheduled after a configuration reload.
 */
public final class ScheduledTasks {

    private static final String PREFIX = "[UltiKits Zero] ";

    private ScheduledTasks() {}

    /**
     * Validates and registers every {@link Scheduled} method.
     *
     * @param instances the managed component instances
     * @param backend the scheduling port
     * @param ledger the registration ledger; one aggregate entry owns the tasks
     * @param logger the logger used for execution failures
     * @param providers the timing providers registered through {@code ZeroBuilder.scheduleTicks}
     * @return the running schedules, which can be rescheduled after a reload
     * @throws ZeroException when a declaration is invalid or a provider fails at activation
     */
    public static Schedules register(
            List<Object> instances,
            RuntimeBackend backend,
            RegistrationLedger ledger,
            Logger logger,
            Map<String, IntSupplier> providers) {
        Objects.requireNonNull(instances, "instances");
        Objects.requireNonNull(backend, "backend");
        Objects.requireNonNull(ledger, "ledger");
        Objects.requireNonNull(logger, "logger");
        Objects.requireNonNull(providers, "providers");
        List<Registration> registrations = new ArrayList<>();
        for (Object instance : instances) {
            for (Class<?> current = instance.getClass();
                    current != null && current != Object.class;
                    current = current.getSuperclass()) {
                for (Method method : current.getDeclaredMethods()) {
                    Scheduled scheduled = method.getAnnotation(Scheduled.class);
                    if (scheduled == null) {
                        continue;
                    }
                    String location = Reflection.describe(method);
                    validate(scheduled, location);
                    Reflection.makeAccessible(method);
                    Registration registration =
                            new Registration(method, instance, location, scheduled, providers);
                    registrations.add(registration);
                }
            }
        }
        Schedules schedules = new Schedules(backend, logger, registrations);
        schedules.start();
        ledger.add("scheduled tasks", schedules::cancelAll);
        return schedules;
    }

    private static void validate(Scheduled scheduled, String location) {
        boolean literalPeriod = scheduled.period() > 0;
        boolean boundPeriod = !scheduled.periodKey().isEmpty();
        if (literalPeriod == boundPeriod) {
            throw new ZeroException(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    "@Scheduled needs exactly one of period or periodKey: " + location);
        }
        if (scheduled.delay() < 0) {
            throw new ZeroException(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    "@Scheduled delay must not be negative: " + location);
        }
        if (scheduled.delay() > 0 && !scheduled.delayKey().isEmpty()) {
            throw new ZeroException(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    "@Scheduled cannot combine delay and delayKey: " + location);
        }
    }

    private static void invoke(Method method, Object instance, Logger logger) {
        try {
            Reflection.invoke(method, instance, new Object[0]);
        } catch (ReflectiveOperationException failure) {
            logger.log(
                    Level.WARNING,
                    PREFIX + "scheduled method failed: " + Reflection.describe(method),
                    failure);
        }
    }

    /** The running schedules owned by one runtime; {@link #cancelAll()} is the ledger inverse. */
    public static final class Schedules {

        private final RuntimeBackend backend;
        private final Logger logger;
        private final List<Registration> registrations;
        private boolean closed;

        private Schedules(RuntimeBackend backend, Logger logger, List<Registration> registrations) {
            this.backend = backend;
            this.logger = logger;
            this.registrations = registrations;
        }

        private void start() {
            for (Registration registration : registrations) {
                registration.start(backend, logger);
            }
        }

        /**
         * Re-resolves every key-bound task and restarts it with the new timing. The phase restarts
         * from zero. A task whose provider fails keeps its previous schedule and contributes a
         * diagnostic; the other tasks still restart.
         *
         * @return one diagnostic per task that could not be rescheduled
         */
        public List<Diagnostic> reschedule() {
            if (closed) {
                throw new ZeroException(
                        ErrorCode.LIFECYCLE_CLOSED, "the scheduled tasks are already cancelled");
            }
            List<Diagnostic> failures = new ArrayList<>();
            for (Registration registration : registrations) {
                if (!registration.bound()) {
                    continue;
                }
                try {
                    registration.start(backend, logger);
                } catch (RuntimeException failure) {
                    failures.add(
                            new Diagnostic(
                                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                                    registration.location,
                                    failure.getMessage() == null
                                            ? failure.getClass().getSimpleName()
                                            : failure.getMessage()));
                }
            }
            return List.copyOf(failures);
        }

        /** Cancels every task; idempotent. */
        public void cancelAll() {
            if (closed) {
                return;
            }
            closed = true;
            for (Registration registration : registrations) {
                registration.cancel();
            }
        }

        /** The number of registered methods, literal and bound. */
        public int size() {
            return registrations.size();
        }
    }

    private static final class Registration {

        private final Method method;
        private final Object instance;
        private final String location;
        private final Scheduled scheduled;
        private final Map<String, IntSupplier> providers;
        private TaskHandle handle;

        private Registration(
                Method method,
                Object instance,
                String location,
                Scheduled scheduled,
                Map<String, IntSupplier> providers) {
            this.method = method;
            this.instance = instance;
            this.location = location;
            this.scheduled = scheduled;
            this.providers = providers;
        }

        private boolean bound() {
            return !scheduled.periodKey().isEmpty() || !scheduled.delayKey().isEmpty();
        }

        private void start(RuntimeBackend backend, Logger logger) {
            long period = resolvePeriod();
            long delay = resolveDelay();
            cancel();
            handle =
                    backend.schedule(
                            delay,
                            period,
                            scheduled.async(),
                            () -> invoke(method, instance, logger));
        }

        private void cancel() {
            if (handle != null) {
                handle.cancel();
                handle = null;
            }
        }

        private long resolvePeriod() {
            if (scheduled.period() > 0) {
                return scheduled.period();
            }
            long value = provider(scheduled.periodKey(), "periodKey").getAsInt();
            if (value <= 0) {
                throw new ZeroException(
                        ErrorCode.CONTAINER_INVALID_COMPONENT,
                        "@Scheduled periodKey '"
                                + scheduled.periodKey()
                                + "' resolved to "
                                + value
                                + "; the period must be positive: "
                                + location);
            }
            return value;
        }

        private long resolveDelay() {
            if (scheduled.delayKey().isEmpty()) {
                return scheduled.delay();
            }
            long value = provider(scheduled.delayKey(), "delayKey").getAsInt();
            return Math.max(0L, value);
        }

        private IntSupplier provider(String key, String attribute) {
            IntSupplier supplier = providers.get(key);
            if (supplier == null) {
                throw new ZeroException(
                        ErrorCode.CONTAINER_INVALID_COMPONENT,
                        "@Scheduled "
                                + attribute
                                + " '"
                                + key
                                + "' is not registered through ZeroBuilder.scheduleTicks: "
                                + location);
            }
            return supplier;
        }
    }
}
