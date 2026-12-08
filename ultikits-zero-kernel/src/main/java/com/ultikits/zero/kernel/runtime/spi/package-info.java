/**
 * Ports implemented by the platform layer: runtime backend, task handles and affinity.
 *
 * <p>Audience: platform adapter authors.
 *
 * <p>Lifecycle: implemented at bootstrap and called during RUN.
 *
 * <p>Thread affinity: defined per method by the implementation; see method javadoc.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero.kernel.runtime.spi;
