package com.ultikits.zero.kernel.runtime;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Schedules a no-argument component method on the runtime scheduler. Delays and periods are
 * expressed in Minecraft ticks (20 ticks per second). Every task is cancelled when the owning
 * {@code Zero} instance closes.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Scheduled {

    /** Initial delay in ticks. */
    long delay() default 0L;

    /** Period in ticks; must be positive. */
    long period();

    /** Whether the task runs on the asynchronous executor. */
    boolean async() default false;
}
