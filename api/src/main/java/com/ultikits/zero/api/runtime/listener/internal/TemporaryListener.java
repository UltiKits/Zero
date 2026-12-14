package com.ultikits.zero.api.runtime.listener.internal;

import com.ultikits.zero.api.runtime.Ticks;
import com.ultikits.zero.api.runtime.listener.ZeroListener;
import com.ultikits.zero.api.runtime.spi.ListenerRegistrar;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.function.Predicate;
import java.util.logging.Level;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;

/**
 * One built temporary listener: the platform registration, the expiry timer and the filter and
 * handler dispatch.
 *
 * <p>All mutable state is guarded by the instance monitor. Registration is idempotent and requires
 * the global thread; removal is idempotent and may run on any thread, including the event thread
 * when the handler returns {@code true}. A filter or handler failure is logged and does not remove
 * the listener.
 */
final class TemporaryListener<E extends Event> implements ZeroListener {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final TemporaryListeners registry;
    private final Class<E> eventType;
    private final EventPriority priority;
    private final boolean ignoreCancelled;
    private final Predicate<E> filter;
    private final Ticks expiresAfter;
    private final EventHandler<E> handler;

    private ListenerRegistrar.Registration registration;
    private TaskHandle expiry;

    TemporaryListener(
            TemporaryListeners registry,
            Class<E> eventType,
            EventPriority priority,
            boolean ignoreCancelled,
            Predicate<E> filter,
            Ticks expiresAfter,
            EventHandler<E> handler) {
        this.registry = registry;
        this.eventType = eventType;
        this.priority = priority;
        this.ignoreCancelled = ignoreCancelled;
        this.filter = filter;
        this.expiresAfter = expiresAfter;
        this.handler = handler;
    }

    /** The event class, used in cleanup diagnostics. */
    Class<E> eventType() {
        return eventType;
    }

    @Override
    public void register() {
        if (!registry.isGlobalThread()) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_OFF_THREAD,
                    "a temporary listener for "
                            + eventType.getName()
                            + " must be registered on the server main thread");
        }
        registry.requireOpen();
        synchronized (this) {
            if (registration != null) {
                return;
            }
            ListenerRegistrar.Registration created =
                    registry.registrar()
                            .register(eventType, priority, ignoreCancelled, this::dispatch);
            TaskHandle timer;
            try {
                timer =
                        expiresAfter == null
                                ? null
                                : registry.scheduler().runLater(expiresAfter, this::unregister);
            } catch (RuntimeException | Error failure) {
                created.unregister();
                throw failure;
            }
            registration = created;
            expiry = timer;
            registry.track(this);
        }
    }

    @Override
    public void unregister() {
        ListenerRegistrar.Registration current;
        TaskHandle timer;
        synchronized (this) {
            current = registration;
            timer = expiry;
            registration = null;
            expiry = null;
            registry.untrack(this);
        }
        if (timer != null) {
            timer.cancel();
        }
        if (current != null) {
            current.unregister();
        }
    }

    @Override
    public boolean isRegistered() {
        synchronized (this) {
            return registration != null;
        }
    }

    private void dispatch(Event event) {
        E typed;
        try {
            typed = eventType.cast(event);
        } catch (ClassCastException mismatch) {
            // The platform only dispatches the registered class or a subclass; a mismatch means the
            // port violated its contract, so there is nothing useful to do with the event.
            return;
        }
        try {
            if (!filter.test(typed)) {
                return;
            }
        } catch (RuntimeException failure) {
            logFailure("filter", failure);
            return;
        }
        boolean once;
        try {
            once = handler.handle(typed);
        } catch (RuntimeException failure) {
            logFailure("handler", failure);
            return;
        }
        if (once) {
            try {
                unregister();
            } catch (RuntimeException failure) {
                logFailure("unregistration", failure);
            }
        }
    }

    private void logFailure(String stage, RuntimeException failure) {
        registry.logger()
                .log(
                        Level.WARNING,
                        PREFIX
                                + "temporary listener "
                                + stage
                                + " failed for "
                                + eventType.getName(),
                        failure);
    }
}
