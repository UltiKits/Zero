/**
 * Universal platform selection: {@link com.ultikits.zero.platform.universal.UniversalPlatform}
 * picks Folia or Paper at runtime for the all-in-one artifact.
 *
 * <p>Audience: plugin authors using {@code com.ultikits:UltiKits-Zero}.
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
package com.ultikits.zero.platform.universal;
