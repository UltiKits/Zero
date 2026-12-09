package com.ultikits.zero.kernel.command.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Refuses a concurrent invocation of the same route while an earlier one is still running. The
 * check is non-blocking: a second invocation is rejected with the {@code command.busy} message
 * instead of waiting, and the lock is released when the route method returns or throws, including
 * on the asynchronous path.
 *
 * <p>The console is always included. A sender re-entering the same route from inside the route
 * method is rejected as well; this annotation never blocks a server thread.
 *
 * @since 0.4.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface UsageLimit {

    /** The admission scope. */
    Scope value() default Scope.SENDER;

    /** How widely an in-flight invocation excludes other invocations. */
    enum Scope {

        /** One sender cannot run this route twice at the same time; other senders can. */
        SENDER,

        /** No sender can run this route while any sender is running it. */
        ALL
    }
}
