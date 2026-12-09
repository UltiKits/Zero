package com.ultikits.zero.kernel.text;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A named placeholder passed to a message template. {@link #string(String, String)} and {@link
 * #number(String, Number)} are inserted as unparsed literal values, so player names and item names
 * cannot inject MiniMessage tags; {@link #parsed(String, String)} opts into parsing and must only
 * be used with trusted input.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public record Arg(String name, String value, boolean parsed) {

    private static final Pattern NAME = Pattern.compile("[a-zA-Z0-9_.-]+");

    public Arg {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(value, "value");
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Invalid placeholder name: " + name);
        }
    }

    /** A literal string value; markup is escaped by the renderer. */
    public static Arg string(String name, String value) {
        return new Arg(name, value, false);
    }

    /** A numeric value rendered as unparsed text. */
    public static Arg number(String name, Number value) {
        return new Arg(name, String.valueOf(value), false);
    }

    /** A trusted MiniMessage value that is parsed at render time. */
    public static Arg parsed(String name, String value) {
        return new Arg(name, value, true);
    }
}
