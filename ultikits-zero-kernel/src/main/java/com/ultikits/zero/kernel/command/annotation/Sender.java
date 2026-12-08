package com.ultikits.zero.kernel.command.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the parameter that receives the command sender. Any {@code CommandSender} subtype narrows
 * the accepted sender: {@code Player} accepts only players, {@code ConsoleCommandSender} accepts
 * only the console, and {@code CommandSender} accepts both.
 *
 * <p>The annotation is optional when the parameter type is a {@code CommandSender} subtype and the
 * parameter has no {@link Arg}; an explicit {@link Arg} always makes the parameter a route
 * argument.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface Sender {}
