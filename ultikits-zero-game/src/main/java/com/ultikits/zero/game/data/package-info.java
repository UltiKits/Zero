/**
 * Typed entities, JSON repositories, queries, pages and transactions.
 *
 * <p>Audience: plugin authors who need durable, typed game data without writing SQL or managing
 * files themselves.
 *
 * <p>Lifecycle: a {@link com.ultikits.zero.game.data.DataStore} is opened by the plugin (usually in
 * {@code onEnable}) and closed in {@code onDisable}; repositories live as long as the store.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}; transactions
 * are single-threaded and cannot be nested.
 *
 * <p>API status: experimental (0.1.0).
 *
 * @since 0.1.0
 */
package com.ultikits.zero.game.data;
