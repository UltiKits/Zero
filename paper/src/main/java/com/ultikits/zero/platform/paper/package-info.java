/**
 * Paper platform entry: {@link com.ultikits.zero.platform.paper.ZeroPlugin} is the base class a
 * plugin extends, and {@link com.ultikits.zero.platform.paper.PaperPlatform} creates the platform
 * it wires. The factory probes the server for Folia's global-region class and selects the matching
 * runtime backend.
 *
 * <p>Audience: plugin authors on Paper and Folia; platform integrators.
 *
 * <p>Lifecycle: the entry is stateless; one platform per Zero instance, created before activation
 * and closed by the composition root.
 *
 * <p>Thread affinity: GLOBAL for creation, factory calls and close.
 *
 * <p>API status: experimental
 *
 * @since 0.5.0
 */
package com.ultikits.zero.platform.paper;
