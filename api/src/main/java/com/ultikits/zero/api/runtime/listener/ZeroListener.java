package com.ultikits.zero.api.runtime.listener;

import com.ultikits.zero.api.runtime.Ticks;
import java.util.function.Predicate;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;

/**
 * A single-event listener built for one purpose and removed when it is no longer needed.
 *
 * <p>{@code Zero.listener(EventClass)} returns a {@link Builder}. The builder carries the event
 * type, an optional {@link Builder#filter(Predicate) filter}, a {@link Builder#priority priority},
 * the cancelled-event policy, an optional {@link Builder#expiresAfter(Ticks) deadline} and the
 * required {@link Builder#eventHandler(EventHandler) handler}. {@link #build()} creates the handle;
 * {@link #register()} installs it.
 *
 * <pre>{@code
 * ZeroListener listener = zero.listener(PlayerInteractEvent.class)
 *         .filter(event -> event.getPlayer().equals(target))
 *         .eventHandler(event -> {
 *             event.getPlayer().sendMessage(Component.text("Block selected."));
 *             return true; // unregister after this event
 *         })
 *         .build();
 * listener.register();
 * }</pre>
 *
 * <p>A component that implements a listener interface remains the right choice for listeners that
 * live as long as the plugin; the container registers and unregisters those. Build a temporary
 * listener for the next matching event, such as selecting a block or waiting for one chat line. A
 * temporary listener is not a component: it is not injected, it owns no state and it never outlives
 * the {@code Zero} instance that created it.
 *
 * <p>Dispatch order per matching event: the event class check, then the filter, then the handler. A
 * filter that returns {@code false} leaves the listener registered. A handler that returns {@code
 * true} unregisters the listener after that event. A filter or handler that throws is logged and
 * ignored; the listener stays registered and other listeners still run.
 *
 * <p>Audience: plugin authors.
 *
 * <p>Lifecycle: created through {@code Zero.listener(...)}, registered on demand and removed by
 * {@link #unregister()}, by a handler that returns {@code true}, by an {@link
 * Builder#expiresAfter(Ticks) expiry}, or by {@code Zero.close()}, which unregisters every
 * temporary listener that is still registered. Using the API after {@code Zero.close()} fails with
 * a {@link com.ultikits.zero.kernel.runtime.ZeroException} carrying {@code ZERO-5002}.
 *
 * <p>Thread affinity: the event thread for the filter and the handler, which is the server global
 * thread except for asynchronous events. {@link #register()} requires the server global thread and
 * otherwise throws a {@link com.ultikits.zero.kernel.runtime.ZeroException} with {@code ZERO-5001}.
 * {@link #unregister()} and {@link #isRegistered()} may run on any thread. Building a listener may
 * run on any thread.
 *
 * <p>API status: experimental
 *
 * @since 0.9.0
 */
public interface ZeroListener {

    /**
     * Installs the listener. Calling it while the listener is already registered has no effect.
     *
     * <p>Thread affinity: the server global thread.
     *
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5001} off the global
     *     thread, or {@code ZERO-5002} after {@code Zero.close()}
     */
    void register();

    /**
     * Removes the listener and cancels a pending expiry. Calling it when the listener is not
     * registered has no effect. The same handle can be registered again afterwards.
     *
     * <p>Thread affinity: any thread. A handler that returns {@code true} calls this from inside
     * the event dispatch.
     */
    void unregister();

    /**
     * Whether the listener is currently installed.
     *
     * <p>Thread affinity: any thread.
     *
     * @return {@code true} between {@link #register()} and {@link #unregister()}
     */
    boolean isRegistered();

    /**
     * Configures one {@link ZeroListener}. Obtain a builder from {@code Zero.listener(Class)};
     * every setter returns the builder.
     *
     * @param <E> the event type
     */
    interface Builder<E extends Event> {

        /**
         * Sets the priority. The default is {@link EventPriority#NORMAL}.
         *
         * @param priority the priority passed to the server registration
         * @return this builder
         * @throws NullPointerException if {@code priority} is {@code null}
         */
        Builder<E> priority(EventPriority priority);

        /**
         * Whether an already cancelled event skips the filter and the handler. The default is
         * {@code false}, which matches a plain {@code @EventHandler} method.
         *
         * @param ignoreCancelled {@code true} to skip cancelled events
         * @return this builder
         */
        Builder<E> ignoreCancelled(boolean ignoreCancelled);

        /**
         * Sets the filter that runs before the handler. The default accepts every event. A filter
         * that returns {@code false} skips the handler and leaves the listener registered.
         *
         * @param filter the filter
         * @return this builder
         * @throws NullPointerException if {@code filter} is {@code null}
         */
        Builder<E> filter(Predicate<E> filter);

        /**
         * Unregisters the listener when the duration elapses without the handler returning {@code
         * true}. The countdown starts at {@link ZeroListener#register()} and restarts when the same
         * handle is registered again. The default is no deadline.
         *
         * <p>A cancelled event that {@link #ignoreCancelled(boolean)} skips does not consume the
         * deadline; only time does.
         *
         * @param duration the time to wait, measured in ticks; {@link Ticks#zero()} unregisters on
         *     the next tick
         * @return this builder
         * @throws NullPointerException if {@code duration} is {@code null}
         */
        Builder<E> expiresAfter(Ticks duration);

        /**
         * Sets the handler. Calling it again replaces the previous handler. A builder without a
         * handler fails at {@link #build()} instead of at dispatch time.
         *
         * @param handler the handler
         * @return this builder
         * @throws NullPointerException if {@code handler} is {@code null}
         */
        Builder<E> eventHandler(EventHandler<E> handler);

        /**
         * Creates the listener. The returned handle is independent; call {@link
         * ZeroListener#register()} to install it.
         *
         * @return a new unregistered listener
         * @throws IllegalStateException when no handler was set
         */
        ZeroListener build();

        /**
         * Sets the handler, builds the listener and registers it.
         *
         * @param handler the handler
         * @return the registered listener
         * @throws NullPointerException if {@code handler} is {@code null}
         * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5001} off the
         *     global thread, or {@code ZERO-5002} after {@code Zero.close()}
         */
        default ZeroListener listen(EventHandler<E> handler) {
            ZeroListener listener = eventHandler(handler).build();
            listener.register();
            return listener;
        }
    }

    /**
     * Handles one matching event. The optional filter has already accepted the event.
     *
     * <p>Thread affinity: the event thread. Asynchronous events call the handler off the server
     * global thread; do not touch world state there without hopping back.
     *
     * @param <E> the event type
     */
    @FunctionalInterface
    interface EventHandler<E extends Event> {

        /**
         * Handles the event.
         *
         * <p>A {@code RuntimeException} is logged and ignored; the listener stays registered.
         *
         * @param event the event
         * @return {@code true} to unregister the listener after this event, {@code false} to keep
         *     listening
         */
        boolean handle(E event);
    }
}
