package com.ultikits.zero.kernel.data;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps an entity field to a JSON property. Supported types are strings, booleans, {@code int},
 * {@code long}, {@code float}, {@code double}, their wrappers, enums, UUIDs and {@code
 * List<String>}. The JSON adapter converts list elements to strings.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Column {

    /** Property name; empty uses the field name. */
    String value() default "";

    /**
     * Designates the natural key and requires unique non-null values. Only one column may set this
     * flag. The JSON backend creates equality indexes on demand for any queried column.
     */
    boolean key() default false;

    /** Whether non-null values must be unique across the table. */
    boolean unique() default false;
}
