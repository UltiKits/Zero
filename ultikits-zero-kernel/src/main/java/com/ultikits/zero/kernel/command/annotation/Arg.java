package com.ultikits.zero.kernel.command.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Binds a method parameter to a route argument. The parameter type selects the parser; a custom
 * {@link com.ultikits.zero.kernel.command.ArgumentType} can be registered on the builder. The
 * annotation takes precedence over sender-type inference, so an annotated {@code Player} parameter
 * is a target argument rather than the command sender.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface Arg {

    /** Argument name used in the route format; empty uses the parameter name. */
    String value() default "";

    /** Default value for an optional argument. */
    String defaultValue() default "";

    /**
     * Built-in suggestion key ({@code players}, {@code worlds}, {@code materials}, {@code
     * booleans}) or a custom key.
     */
    String suggest() default "";
}
