/**
 * Lifecycle phases, scheduling affinity, the registration ledger and diagnostics.
 *
 * <p>Audience: slice owners and plugin authors.
 *
 * <p>Lifecycle: activated during ACTIVATE and released at CLOSE.
 *
 * <p>Thread affinity: GLOBAL for effects; CALLER for pure values.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero.kernel.runtime;
