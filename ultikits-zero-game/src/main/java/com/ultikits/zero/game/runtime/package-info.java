/**
 * Scheduler entry point exposing GLOBAL and ASYNC affinity without Bukkit task ids.
 *
 * <p>Audience: plugin authors.
 *
 * <p>Lifecycle: tasks are cancelled at CLOSE and never outlive the Zero instance.
 *
 * <p>Thread affinity: GLOBAL unless a method documents ASYNC.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero.game.runtime;
