/**
 * The entry contract for UltiKits Zero: {@code Zero}, {@code ZeroBuilder} and {@code ZeroPlugin}.
 *
 * <p>Nothing else belongs in this package; the composition root lives in {@code
 * bootstrap.internal}.
 *
 * <p>Audience: plugin authors.
 *
 * <p>Lifecycle: constructed during {@code onEnable} and closed during {@code onDisable}.
 *
 * <p>Thread affinity: GLOBAL for construction, enable and close; CALLER for value accessors.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero;
