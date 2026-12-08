package com.ultikits.zero.kernel.text;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * An immutable text value: either a literal, a MiniMessage template, or a message-key lookup that
 * is resolved against the catalog at render time. Plain text never parses markup; parsed text and
 * catalog templates do. A template or key may carry named arguments that are rendered with it.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public final class Text {

    private final String value;
    private final boolean parsed;
    private final MessageKey key;
    private final List<Arg> arguments;

    private Text(String value, boolean parsed, MessageKey key, List<? extends Arg> arguments) {
        this.value = Objects.requireNonNull(value, "value");
        this.parsed = parsed;
        this.key = key;
        this.arguments = List.copyOf(Objects.requireNonNull(arguments, "arguments"));
        Set<String> names = new HashSet<>();
        for (Arg argument : this.arguments) {
            Objects.requireNonNull(argument, "argument");
            if (!names.add(argument.name())) {
                throw new IllegalArgumentException("Duplicate text argument: " + argument.name());
            }
        }
    }

    /** Literal text; MiniMessage tags are shown verbatim and never parsed. */
    public static Text plain(String value) {
        return new Text(value, false, null, List.of());
    }

    /** Trusted MiniMessage template supplied by the plugin author. */
    public static Text parsed(String value) {
        return new Text(value, true, null, List.of());
    }

    /**
     * Trusted MiniMessage template with named arguments supplied by the plugin author.
     *
     * @param value the MiniMessage template
     * @param arguments the named arguments
     * @return the parsed text value
     * @throws IllegalArgumentException when two arguments share a name
     * @since 0.3.0
     */
    public static Text parsed(String value, Arg... arguments) {
        return new Text(value, true, null, List.of(arguments));
    }

    /** A catalog lookup resolved at render time. */
    public static Text key(MessageKey key) {
        return new Text("", true, Objects.requireNonNull(key, "key"), List.of());
    }

    /**
     * A catalog lookup with named arguments resolved at render time.
     *
     * @param key the catalog key
     * @param arguments the named arguments
     * @return the deferred text value
     * @throws IllegalArgumentException when two arguments share a name
     * @since 0.3.0
     */
    public static Text of(MessageKey key, Arg... arguments) {
        return new Text(
                "",
                true,
                Objects.requireNonNull(key, "key"),
                List.of(Objects.requireNonNull(arguments, "arguments")));
    }

    /**
     * A catalog lookup with named arguments resolved at render time.
     *
     * @param key the catalog key
     * @param arguments the named arguments
     * @return the deferred text value
     * @throws IllegalArgumentException when two arguments share a name
     * @since 0.3.0
     */
    public static Text of(MessageKey key, List<? extends Arg> arguments) {
        return new Text(
                "", true, Objects.requireNonNull(key, "key"), Objects.requireNonNull(arguments));
    }

    /**
     * The arguments carried by this value, in declaration order.
     *
     * @return an immutable argument list
     * @since 0.3.0
     */
    public List<Arg> arguments() {
        return arguments;
    }

    /** The literal value, or an empty string for a key lookup. */
    public String value() {
        return value;
    }

    /** Whether the rendered template is parsed as MiniMessage. */
    public boolean isParsed() {
        return parsed;
    }

    /** Whether this value is a catalog lookup. */
    public boolean isKey() {
        return key != null;
    }

    /** The key for a catalog lookup; empty for literals and templates. */
    public Optional<MessageKey> key() {
        return Optional.ofNullable(key);
    }

    @Override
    public String toString() {
        return key == null ? value : key.toString();
    }
}
