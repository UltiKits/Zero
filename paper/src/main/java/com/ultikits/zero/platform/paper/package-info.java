/**
 * Paper platform entry: the {@link com.ultikits.zero.platform.paper.PaperPlatform} that wires the
 * Bukkit adapters and Paper registry-backed dialogs.
 *
 * <p>Audience: plugin authors on Paper; platform integrators.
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
package com.ultikits.zero.platform.paper;
