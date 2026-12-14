/**
 * Composition SPI: the {@link com.ultikits.zero.api.entry.Platform} abstract factory that every
 * platform implementation provides, and the {@link com.ultikits.zero.api.entry.PlatformFactory}
 * that a progressive-adoption plugin carries to resolve its platform.
 *
 * <p>Audience: platform integrators and plugin authors.
 *
 * <p>Lifecycle: one instance per {@code Zero}, constructed by the plugin author before activation
 * and closed by the composition root. The port factories are called when the corresponding slice is
 * first needed, not all at activation.
 *
 * <p>Thread affinity: GLOBAL for platform construction and close. Lazy factories for text, item
 * rendering and selection may run on the calling thread. See {@link
 * com.ultikits.zero.api.entry.Platform} for the individual contracts.
 *
 * <p>API status: experimental
 *
 * @since 0.5.0
 */
package com.ultikits.zero.api.entry;
