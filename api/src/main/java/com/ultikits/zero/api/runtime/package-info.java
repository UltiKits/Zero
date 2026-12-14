/**
 * Scheduler entry point exposing GLOBAL and ASYNC affinity without Bukkit task ids.
 *
 * <p>Audience: plugin authors.
 *
 * <p>Lifecycle: tasks are cancelled at CLOSE and never outlive the Zero instance.
 *
 * <p>Thread affinity: CALLER for scheduling a task. Its action runs on the requested GLOBAL or
 * ASYNC thread. Runtime reloads run on the global thread.
 *
 * <p>API status: experimental
 *
 * @since 0.5.0
 */
package com.ultikits.zero.api.runtime;
