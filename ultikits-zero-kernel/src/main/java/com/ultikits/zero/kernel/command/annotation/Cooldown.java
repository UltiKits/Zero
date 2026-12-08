package com.ultikits.zero.kernel.command.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Per-sender, per-route cooldown in seconds. Cooldowns are held in memory by the owning {@code
 * Zero} instance and do not survive a restart.
 *
 * <p>Declare either a literal {@link #value()} or a provider {@link #key()}, never both. A key is
 * resolved on every invocation through {@code ZeroBuilder.cooldown(String, IntSupplier)}, so a
 * value read from configuration takes effect immediately after a reload. A resolved value that is
 * zero or negative disables the cooldown for that invocation.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Cooldown {

    /**
     * Cooldown in seconds; must be positive when no {@link #key()} is set.
     *
     * @since 0.1.0
     */
    int value() default 0;

    /**
     * Provider key registered on the builder; mutually exclusive with {@link #value()}.
     *
     * @return the key, or an empty string for the literal form
     * @since 0.4.0
     */
    String key() default "";
}
