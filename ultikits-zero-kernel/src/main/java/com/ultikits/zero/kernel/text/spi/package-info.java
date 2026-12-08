/**
 * Text backend port: MiniMessage rendering, catalog loading and locale resolution.
 *
 * <p>Audience: platform adapter authors.
 *
 * <p>Lifecycle: catalogs load at ACTIVATE and reload explicitly.
 *
 * <p>Thread affinity: CALLER for rendering; ASYNC for file loading.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero.kernel.text.spi;
