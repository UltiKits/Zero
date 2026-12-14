/**
 * Runtime platform ports: per-event listener registration.
 *
 * <p>{@link com.ultikits.zero.api.runtime.spi.ListenerRegistrar} is the registration port used by
 * {@code Zero.listener(Class)}. It mirrors the platform's per-event registration without exposing
 * the server's listener type; the runtime-owned temporary-listener registry enforces the
 * registration, filter, handler and cleanup rules.
 *
 * <p>Audience: platform integrators.
 *
 * <p>Lifecycle: one registrar per platform, created on demand by {@code
 * Platform#listenerRegistrar()} and used until the owning {@code Zero} instance closes. Removing a
 * registration is idempotent.
 *
 * <p>Thread affinity: registration is GLOBAL; removal is CALLER. The executor runs on the event
 * thread.
 *
 * <p>API status: experimental
 *
 * @since 0.9.0
 */
package com.ultikits.zero.api.runtime.spi;
