package com.ultikits.zero.kernel.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Length bounds for a string or collection configuration field.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Size {

    /** Inclusive minimum length. */
    int min() default 0;

    /** Inclusive maximum length. */
    int max() default Integer.MAX_VALUE;
}
