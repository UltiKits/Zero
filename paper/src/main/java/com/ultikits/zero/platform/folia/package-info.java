/**
 * Folia runtime backend: {@link com.ultikits.zero.platform.folia.FoliaPlatform} creates the
 * platform with regionized scheduling. {@code PaperPlatform} selects it automatically when the
 * server exposes Folia's global-region class; everything except scheduling reuses the Paper
 * adapters.
 *
 * <p>Audience: platform integrators.
 *
 * <p>Lifecycle: the factory is stateless; one platform per Zero instance, created before activation
 * and closed by the composition root.
 *
 * <p>Thread affinity: GLOBAL for creation, factory calls and close.
 *
 * <p>API status: experimental
 *
 * @since 0.5.0
 */
package com.ultikits.zero.platform.folia;
