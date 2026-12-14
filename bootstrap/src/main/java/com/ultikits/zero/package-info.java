/**
 * The entry contract for UltiKits Zero: {@code Zero} and {@code ZeroBuilder}.
 *
 * <p>Adoption is progressive. {@code Zero.builder(JavaPlugin, Platform)} plus explicit declarations
 * is the ordinary-{@code JavaPlugin} entry; {@code ZeroPlugin} in the Paper platform package is the
 * full-lifecycle convenience tier. A builder without declarations starts the runtime and scheduler.
 * Other services initialize when requested.
 *
 * <p>Nothing else belongs in this package; the composition root lives in {@code
 * bootstrap.internal}.
 *
 * <p>Audience: plugin authors.
 *
 * <p>Lifecycle: constructed during {@code onEnable} and closed during {@code onDisable}.
 *
 * <p>Thread affinity: GLOBAL for construction, enable, reload, close, repository access and
 * creating the UI, data store or an undeclared configuration model. Other accessors use CALLER.
 * Each returned service has its own contract.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero;
