package com.ultikits.zero.kernel.command.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a command root on a class. The class is instantiated by the container, its
 * {@code @Autowired} members are injected, and every {@link Subcommand} method becomes a route.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Command {

    /** The root command name, lowercase and without a slash. */
    String name();

    /** Extra root names; each must be unique across the plugin. */
    String[] aliases() default {};

    /** Root permission; empty means no permission check. */
    String permission() default "";

    /** One-line description used in the generated help. */
    String description() default "";

    /** Whether the sender must be a server operator in addition to any permission. */
    boolean requireOp() default false;
}
