/**
 * The signal API: writable state, derived values, effects and asynchronous transitions owned by a
 * scope tree.
 *
 * <p>{@link com.ultikits.zero.api.runtime.signal.SignalScope} is the entry point. The composition
 * root creates one root scope per {@code Zero} instance; obtain it from {@code Zero#signals()} or
 * inject it into a component. A component creates a {@link
 * com.ultikits.zero.api.runtime.signal.Signal} for each piece of mutable state, derives values with
 * {@link com.ultikits.zero.api.runtime.signal.SignalScope#computed(java.util.function.Function)},
 * and observes them with {@link
 * com.ultikits.zero.api.runtime.signal.SignalScope#effect(java.util.function.Consumer)}.
 *
 * <p>The signal graph complements the IoC container; it does not replace it. The container still
 * owns object identity, construction and singleton components, while a scope owns the lifetime of
 * states, computed values, effects and the resources registered through {@link
 * com.ultikits.zero.api.runtime.signal.Ref#onDispose(Runnable)}.
 *
 * <p>Audience: plugin authors. Lifecycle: the root scope initializes on first injection or accessor
 * use. {@code Zero.close()} disposes it after the container closes. The code that forks a child
 * scope owns its lifetime. Thread affinity: writes, computed reads, effect creation and scope
 * operations require the server global thread and throw a {@link
 * com.ultikits.zero.kernel.runtime.ZeroException} with {@code ZERO-4202} otherwise; a state signal
 * may be read from any thread as a snapshot.
 *
 * <p>API status: experimental.
 *
 * @since 0.7.0
 */
package com.ultikits.zero.api.runtime.signal;
