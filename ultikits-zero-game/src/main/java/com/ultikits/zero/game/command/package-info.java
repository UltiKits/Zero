/**
 * The command execution context handed to plugin command methods, plus the suggestion-provider
 * contract used for tab completion.
 *
 * <p>Audience: plugin authors.
 *
 * <p>Lifecycle: one instance per dispatch.
 *
 * <p>Thread affinity: GLOBAL unless the method is annotated @Async.
 *
 * <p>API status: experimental
 *
 * @since 0.1.0
 */
package com.ultikits.zero.game.command;
