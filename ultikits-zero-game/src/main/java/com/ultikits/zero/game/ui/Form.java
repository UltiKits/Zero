package com.ultikits.zero.game.ui;

import com.ultikits.zero.kernel.text.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * A chat-driven form: the backend prompts for each field in order and submits the collected values.
 * Answers are keyed by the field key and are never parsed into types by the form itself.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public final class Form {

    private static final Pattern KEY = Pattern.compile("[a-z0-9_-]+");

    private final Text title;
    private final List<Field> fields;
    private final Consumer<Map<String, String>> onSubmit;

    private Form(Builder builder) {
        this.title = builder.title;
        this.fields = List.copyOf(builder.fields);
        this.onSubmit = builder.onSubmit;
    }

    public static Builder builder(Text title) {
        return new Builder(title);
    }

    public Text title() {
        return title;
    }

    public List<Field> fields() {
        return fields;
    }

    public Consumer<Map<String, String>> onSubmit() {
        return onSubmit;
    }

    /** One prompt. */
    public record Field(String key, Text label, boolean required) {

        public Field {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }
    }

    public static final class Builder {

        private final Text title;
        private final List<Field> fields = new ArrayList<>();
        private Consumer<Map<String, String>> onSubmit = values -> {};

        private Builder(Text title) {
            this.title = Objects.requireNonNull(title, "title");
        }

        public Builder field(String key, Text label, boolean required) {
            if (!KEY.matcher(key).matches()) {
                throw new IllegalArgumentException("invalid field key: " + key);
            }
            fields.add(new Field(key, label, required));
            return this;
        }

        public Builder onSubmit(Consumer<Map<String, String>> action) {
            this.onSubmit = Objects.requireNonNull(action, "action");
            return this;
        }

        public Form build() {
            if (fields.isEmpty()) {
                throw new IllegalStateException("a form needs at least one field");
            }
            return new Form(this);
        }
    }
}
