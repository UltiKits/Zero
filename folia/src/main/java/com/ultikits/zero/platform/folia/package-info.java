/**
 * Folia platform entry: the {@link com.ultikits.zero.platform.folia.FoliaPlatform} that reuses the
 * Paper adapters with a regionized runtime backend.
 *
 * <p>Audience: plugin authors on Folia; platform integrators.
 *
 * <p>Lifecycle: one platform per Zero instance, constructed before activation and closed by the
 * composition root.
 *
 * <p>Thread affinity: GLOBAL for construction, factory calls and close.
 *
 * <p>API status: experimental
 *
 * @since 0.5.0
 */
package com.ultikits.zero.platform.folia;
