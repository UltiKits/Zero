package com.ultikits.zero.kernel.runtime;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a component field whose per-player entries are removed when the player quits. The field
 * must be initialized to a mutable collection and must not be replaced after activation.
 *
 * <p>Supported shapes:
 *
 * <ul>
 *   <li>{@code Map<UUID, ?>}: the entry whose key is the quitting player is removed;
 *   <li>{@code Set<UUID>}: the quitting player's identifier is removed;
 *   <li>{@code Map<?, UUID>}: every entry whose value is the quitting player is removed.
 * </ul>
 *
 * <p>Any other shape fails activation with {@code ZERO-4104}. Entries are held in memory only;
 * persisting a player's data is the data slice's job, not this annotation's.
 *
 * <p>Lifecycle: read once at DISCOVER; entries purge once per player quit.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.4.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface PlayerCache {}
