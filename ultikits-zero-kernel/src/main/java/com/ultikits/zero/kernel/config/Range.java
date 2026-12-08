package com.ultikits.zero.kernel.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Numeric bounds for a configuration field.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Range {

    /** Inclusive minimum. */
    long min() default Long.MIN_VALUE;

    /** Inclusive maximum. */
    long max() default Long.MAX_VALUE;
}
