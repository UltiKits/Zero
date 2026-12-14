package com.ultikits.zero.api.runtime.listener.internal;

import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.Ticks;
import com.ultikits.zero.api.runtime.listener.ZeroListener;
import com.ultikits.zero.api.runtime.spi.ListenerRegistrar;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;

/**
 * The temporary listeners of one {@code Zero} instance.
 *
 * <p>The composition root creates one registry on first use and owns it: {@code Zero.close()}
 * unregisters every listener that is still registered. The registry also settles the checks that
 * every builder shares: the event type must be a server event and the listener must be registered
 * before {@code Zero.close()}. The per-listener dispatch state lives in {@link TemporaryListener}.
 *
 * <p>Registration and close both run on the global thread, so they cannot race. Removing a listener
 * may run on any thread, including an asynchronous event thread whose handler returns {@code true};
 * the registry only guards its own bookkeeping and never holds a lock across a server call.
 *
 * <p>Implementation package. It is public so the composition root can create it; it is not part of
 * the public contract.
 */
public final class TemporaryListeners {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final ListenerRegistrar registrar;
    private final Scheduler scheduler;
    private final BooleanSupplier globalThread;
    private final Logger logger;
    private final Set<TemporaryListener<?>> active = new LinkedHashSet<>();
    private boolean closed;

    private TemporaryListeners(
            ListenerRegistrar registrar,
            Scheduler scheduler,
            BooleanSupplier globalThread,
            Logger logger) {
        this.registrar = registrar;
        this.scheduler = scheduler;
        this.globalThread = globalThread;
        this.logger = logger;
    }

    /**
     * Creates the registry for one runtime.
     *
     * @param registrar the platform registration port
     * @param scheduler the scheduler used by {@link TemporaryListener} expiries
     * @param globalThread answers whether the calling thread is the server global thread
     * @param logger the plugin logger
     * @return a new registry with no active listener
     * @throws NullPointerException if an argument is {@code null}
     */
    public static TemporaryListeners create(
            ListenerRegistrar registrar,
            Scheduler scheduler,
            BooleanSupplier globalThread,
            Logger logger) {
        return new TemporaryListeners(
                Objects.requireNonNull(registrar, "registrar"),
                Objects.requireNonNull(scheduler, "scheduler"),
                Objects.requireNonNull(globalThread, "globalThread"),
                Objects.requireNonNull(logger, "logger"));
    }

    /**
     * Starts building a listener for the event type.
     *
     * <p>Thread affinity: any thread; no server state is touched until {@link
     * ZeroListener#register()}.
     *
     * @param eventType a concrete server event class
     * @param <E> the event type
     * @return a builder owned by this registry
     * @throws NullPointerException if {@code eventType} is {@code null}
     * @throws IllegalArgumentException when the class is not a server event
     * @throws ZeroException with {@code ZERO-5002} after close
     */
    public <E extends Event> ZeroListener.Builder<E> builder(Class<E> eventType) {
        Objects.requireNonNull(eventType, "eventType");
        if (!Event.class.isAssignableFrom(eventType)) {
            throw new IllegalArgumentException(
                    eventType.getName() + " is not a server event class");
        }
        requireOpen();
        return new BuilderImpl<>(this, eventType);
    }

    /**
     * Unregisters every active listener. Idempotent; a failing removal is logged and the remaining
     * listeners are still removed.
     *
     * <p>Thread affinity: the server global thread.
     */
    public void close() {
        List<TemporaryListener<?>> snapshot;
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            snapshot = new ArrayList<>(active);
            active.clear();
        }
        for (TemporaryListener<?> listener : snapshot) {
            try {
                listener.unregister();
            } catch (RuntimeException failure) {
                logger.log(
                        Level.WARNING,
                        PREFIX
                                + "temporary listener cleanup failed for "
                                + listener.eventType().getName(),
                        failure);
            }
        }
    }

    synchronized void track(TemporaryListener<?> listener) {
        active.add(listener);
    }

    synchronized void untrack(TemporaryListener<?> listener) {
        active.remove(listener);
    }

    synchronized void requireOpen() {
        if (closed) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_CLOSED,
                    "cannot use a temporary listener after Zero.close()");
        }
    }

    boolean isGlobalThread() {
        return globalThread.getAsBoolean();
    }

    ListenerRegistrar registrar() {
        return registrar;
    }

    Scheduler scheduler() {
        return scheduler;
    }

    Logger logger() {
        return logger;
    }

    /** The fluent configuration shared by every temporary listener. */
    private static final class BuilderImpl<E extends Event> implements ZeroListener.Builder<E> {

        private final TemporaryListeners registry;
        private final Class<E> eventType;
        private EventPriority priority = EventPriority.NORMAL;
        private boolean ignoreCancelled;
        private Predicate<E> filter = ignored -> true;
        private Ticks expiresAfter;
        private ZeroListener.EventHandler<E> handler;

        private BuilderImpl(TemporaryListeners registry, Class<E> eventType) {
            this.registry = registry;
            this.eventType = eventType;
        }

        @Override
        public ZeroListener.Builder<E> priority(EventPriority priority) {
            this.priority = Objects.requireNonNull(priority, "priority");
            return this;
        }

        @Override
        public ZeroListener.Builder<E> ignoreCancelled(boolean ignoreCancelled) {
            this.ignoreCancelled = ignoreCancelled;
            return this;
        }

        @Override
        public ZeroListener.Builder<E> filter(Predicate<E> filter) {
            this.filter = Objects.requireNonNull(filter, "filter");
            return this;
        }

        @Override
        public ZeroListener.Builder<E> expiresAfter(Ticks duration) {
            this.expiresAfter = Objects.requireNonNull(duration, "duration");
            return this;
        }

        @Override
        public ZeroListener.Builder<E> eventHandler(ZeroListener.EventHandler<E> handler) {
            this.handler = Objects.requireNonNull(handler, "handler");
            return this;
        }

        @Override
        public ZeroListener build() {
            if (handler == null) {
                throw new IllegalStateException(
                        "a temporary listener for "
                                + eventType.getName()
                                + " requires eventHandler(...)");
            }
            return new TemporaryListener<>(
                    registry, eventType, priority, ignoreCancelled, filter, expiresAfter, handler);
        }
    }
}
