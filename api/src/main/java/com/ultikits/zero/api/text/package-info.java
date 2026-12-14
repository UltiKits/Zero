/**
 * Messages facade bound to the plugin namespace: render and send localized text.
 *
 * <p>Audience: plugin authors.
 *
 * <p>Lifecycle: the first request for the facade loads catalogs. Reload them explicitly through
 * {@code Messages.reload()} or {@code Zero.reload()}.
 *
 * <p>Thread affinity: CALLER for rendering; GLOBAL for audience delivery.
 *
 * <p>API status: experimental
 *
 * @since 0.5.0
 */
package com.ultikits.zero.api.text;
