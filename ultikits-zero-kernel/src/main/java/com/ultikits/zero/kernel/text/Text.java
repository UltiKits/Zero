package com.ultikits.zero.kernel.text;

import java.util.Objects;
import java.util.Optional;

/**
 * An immutable text value: either a literal, a MiniMessage template, or a message-key lookup that
 * is resolved against the catalog at render time. Plain text never parses markup; parsed text and
 * catalog templates do.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public final class Text {

    private final String value;
    private final boolean parsed;
    private final MessageKey key;

    private Text(String value, boolean parsed, MessageKey key) {
        this.value = Objects.requireNonNull(value, "value");
        this.parsed = parsed;
        this.key = key;
    }

    /** Literal text; MiniMessage tags are shown verbatim and never parsed. */
    public static Text plain(String value) {
        return new Text(value, false, null);
    }

    /** Trusted MiniMessage template supplied by the plugin author. */
    public static Text parsed(String value) {
        return new Text(value, true, null);
    }

    /** A catalog lookup resolved at render time. */
    public static Text key(MessageKey key) {
        return new Text("", true, Objects.requireNonNull(key, "key"));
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
