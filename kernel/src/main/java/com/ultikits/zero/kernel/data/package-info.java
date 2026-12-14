/**
 * Entity metadata, repositories, queries and pages for the data slice.
 *
 * <p>Audience: data slice owners and plugin authors.
 *
 * <p>Lifecycle: the store opens on first use. Tables load on first repository access. The runtime
 * closes the store during shutdown.
 *
 * <p>Thread affinity: GLOBAL for repository reads, writes and transactions. The JSON backend
 * persists ordinary writes asynchronously. Opening tables and shutdown perform synchronous I/O.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero.kernel.data;
