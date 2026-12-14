/**
 * Single-event temporary listeners built and registered outside the container.
 *
 * <p>{@link com.ultikits.zero.api.runtime.listener.ZeroListener} is the handle and {@link
 * com.ultikits.zero.api.runtime.listener.ZeroListener.Builder} is the fluent configuration obtained
 * from {@code Zero#listener(Class)}. Use it for the next matching event, such as a block selection
 * or one chat line; a component that implements a listener interface remains the right choice for
 * listeners that live as long as the plugin.
 *
 * <p>Audience: plugin authors.
 *
 * <p>Lifecycle: registration is explicit and temporary. A handler that returns {@code true}, an
 * expiry, {@link com.ultikits.zero.api.runtime.listener.ZeroListener#unregister()} and {@code
 * Zero.close()} all remove the registration; none of them outlives the owning instance.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.api.runtime.listener.ZeroListener#register()} is
 * GLOBAL, {@code unregister()} and {@code isRegistered()} are CALLER, and the filter and handler
 * run on the event thread. The composition root supplies the platform registration port through
 * {@code Platform.listenerRegistrar()} and enforces the same rules for custom platforms.
 *
 * <p>API status: experimental
 *
 * @since 0.9.0
 */
package com.ultikits.zero.api.runtime.listener;
