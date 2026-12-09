/**
 * Composition SPI: the {@link com.ultikits.zero.api.entry.Platform} abstract factory that every
 * platform implementation provides.
 *
 * <p>Audience: platform integrators.
 *
 * <p>Lifecycle: one instance per {@code Zero}, constructed by the plugin author before activation
 * and closed by the composition root.
 *
 * <p>Thread affinity: GLOBAL for construction, factory calls and close; the returned ports follow
 * their own contracts.
 *
 * <p>API status: experimental
 *
 * @since 0.5.0
 */
package com.ultikits.zero.api.entry;
