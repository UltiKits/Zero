package com.ultikits.zero.kernel.data;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps an entity field to a JSON property. Supported types are strings, primitives and their
 * wrappers, enums, UUIDs and {@code List<String>}.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Column {

    /** Property name; empty uses the field name. */
    String value() default "";

    /** Whether this is the natural key; at most one column may set it. */
    boolean key() default false;

    /** Whether values must be unique across the table. */
    boolean unique() default false;
}
