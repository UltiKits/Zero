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
 * <p>A method declares either a literal {@link #period()} or a {@link #periodKey()} that resolves
 * through {@code ZeroBuilder.scheduleTicks}; exactly one of the two is required. A key-bound task
 * is re-resolved by {@code Zero.reload()}, so an operator can change the interval in configuration
 * without a restart; the task restarts with a fresh phase.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Scheduled {

    /** Initial delay in ticks; ignored when {@link #delayKey()} is set. */
    long delay() default 0L;

    /**
     * Period in ticks; must be positive unless {@link #periodKey()} is set.
     *
     * @since 0.1.0
     */
    long period() default 0L;

    /**
     * The provider key registered through {@code ZeroBuilder.scheduleTicks(String, IntSupplier)}
     * that supplies the period in ticks. A resolved value of zero or less fails activation.
     *
     * @return the provider key, or an empty string for a literal period
     * @since 0.4.0
     */
    String periodKey() default "";

    /**
     * The provider key registered through {@code ZeroBuilder.scheduleTicks(String, IntSupplier)}
     * that supplies the initial delay in ticks. A negative value is treated as zero. An empty
     * string uses {@link #delay()}.
     *
     * @return the provider key, or an empty string for a literal delay
     * @since 0.4.0
     */
    String delayKey() default "";

    /** Whether the task runs on the asynchronous executor. */
    boolean async() default false;
}
