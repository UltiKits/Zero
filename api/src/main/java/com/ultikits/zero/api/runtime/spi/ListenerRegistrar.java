package com.ultikits.zero.api.runtime.spi;

import java.util.function.Consumer;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;

/**
 * The platform port for registering one callback for one event type.
 *
 * <p>{@code Zero.listener(Class)} uses this port; a plugin normally never calls it directly. A
 * custom platform returns an implementation from {@code Platform.listenerRegistrar()}. The shipped
 * implementation creates one server listener per registration, so removing a registration leaves
 * every other registration untouched.
 *
 * <p>Audience: platform integrators.
 *
 * <p>Lifecycle: created by the platform factory on demand and used until the owning {@code Zero}
 * instance closes. The runtime unregisters every remaining temporary listener before it calls
 * {@code Platform.close()}.
 *
 * <p>Thread affinity: {@link #register(Class, EventPriority, boolean, Consumer)} must run on the
 * server global thread. The returned {@link Registration} may be removed from any thread.
 *
 * <p>API status: experimental
 *
 * @since 0.9.0
 */
public interface ListenerRegistrar {

    /**
     * Registers the executor for the event type. The server invokes it once per matching event,
     * including on the event's own thread, which is asynchronous for asynchronous events.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @param eventType a concrete server event class with a handler list
     * @param priority the event priority
     * @param ignoreCancelled whether an already cancelled event skips the executor
     * @param executor the callback that receives the event
     * @return a handle that removes exactly this registration
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException when the server rejects the event class
     */
    Registration register(
            Class<? extends Event> eventType,
            EventPriority priority,
            boolean ignoreCancelled,
            Consumer<Event> executor);

    /**
     * One removable registration returned by {@link #register(Class, EventPriority, boolean,
     * Consumer)}.
     */
    @FunctionalInterface
    interface Registration {

        /**
         * Removes the registration. Calling it more than once has no effect.
         *
         * <p>Thread affinity: any thread.
         */
        void unregister();
    }
}
