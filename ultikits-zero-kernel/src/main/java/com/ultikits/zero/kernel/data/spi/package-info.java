/**
 * Data store port: row access, indexing and atomic commit.
 *
 * <p>Audience: platform adapter authors.
 *
 * <p>Lifecycle: opened at ACTIVATE and closed at CLOSE.
 *
 * <p>Thread affinity: ASYNC for I/O; never touches server state.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero.kernel.data.spi;
