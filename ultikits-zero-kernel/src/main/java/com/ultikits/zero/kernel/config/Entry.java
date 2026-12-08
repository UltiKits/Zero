package com.ultikits.zero.kernel.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Binds one field to a dotted YAML path. A missing key is appended to the file with the declared
 * comment; keys the plugin does not know are preserved.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Entry {

    /** Dotted path; empty uses the field name. */
    String path() default "";

    /** Comment written above a generated key. */
    String comment() default "";
}
