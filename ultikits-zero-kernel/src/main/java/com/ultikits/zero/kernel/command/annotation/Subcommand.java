package com.ultikits.zero.kernel.command.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares one route of a command. The format uses literal tokens, required {@code <name>}
 * arguments, optional {@code [name]} arguments and a final greedy argument ({@code <name...>} or
 * {@code [name...]}).
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Subcommand {

    /** Route format, for example {@code buy <item> [amount]}; empty means the root route. */
    String value();

    /** Route permission; empty inherits the root permission. */
    String permission() default "";

    /** One-line description used in the generated help. */
    String description() default "";

    /**
     * Whether the sender must be a server operator in addition to any permission. A route value
     * narrows the root command; it can never relax {@link Command#requireOp()}.
     *
     * @since 0.2.0
     */
    boolean requireOp() default false;
}
