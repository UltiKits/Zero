package com.ultikits.zero.kernel.command;

/**
 * Parses one raw argument into a typed value. Register an implementation on the builder for
 * application-specific types; the parser runs on the command thread.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} (or {@code
 * ASYNC} when the route is annotated with {@link
 * com.ultikits.zero.kernel.command.annotation.Async}).
 *
 * @param <T> the parsed type
 * @since 0.1.0
 */
@FunctionalInterface
public interface ArgumentType<T> {

    /**
     * Parses a value. Throw {@link IllegalArgumentException} with a short reason when the input is
     * invalid; the command reports it as {@code ZERO-1103}.
     */
    T parse(String input);
}
