/**
 * Typed configuration model, entry constraints and field-level validation results.
 *
 * <p>Audience: config slice owners and plugin authors.
 *
 * <p>Lifecycle: declared models bind during activation. Other models bind on first access. Reload
 * one model explicitly or call {@code Zero.reload()} to refresh every bound model.
 *
 * <p>Thread affinity: GLOBAL for binding, reload and save. CALLER for value reads.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero.kernel.config;
