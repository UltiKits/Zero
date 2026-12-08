package com.ultikits.zero.game.ui;

import com.ultikits.zero.kernel.text.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.bukkit.entity.Player;

/**
 * A dialog form: the backend prompts for each field and submits the collected values. Answers are
 * keyed by the field key and remain strings: a toggle submits {@code true}/{@code false}, a number
 * submits its textual value without a trailing {@code .0}, and a choice submits the selected option
 * id. The form itself never converts an answer to a domain type.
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
    private final Consumer<Player> onCancel;

    private Form(Builder builder) {
        this.title = builder.title;
        this.fields = List.copyOf(builder.fields);
        this.onSubmit = builder.onSubmit;
        this.onCancel = builder.onCancel;
    }

    /** Starts building a form. */
    public static Builder builder(Text title) {
        return new Builder(title);
    }

    /** The dialog title. */
    public Text title() {
        return title;
    }

    /** The declared fields, in declaration order. */
    public List<Field> fields() {
        return fields;
    }

    public Consumer<Map<String, String>> onSubmit() {
        return onSubmit;
    }

    /**
     * The action run when the player presses the cancel button; defaults to a no-op. A blank
     * required field is not a cancellation: the form is shown again.
     *
     * @return the cancel action
     * @since 0.4.0
     */
    public Consumer<Player> onCancel() {
        return onCancel;
    }

    /** One prompt; the concrete type selects the dialog input. */
    public sealed interface Field permits TextField, ToggleField, NumberField, ChoiceField {

        /** The answer key, also used as the dialog input key. */
        String key();

        /** The label shown next to the input. */
        Text label();
    }

    /**
     * A free-text input.
     *
     * @param key the answer key
     * @param label the label shown next to the input
     * @param required whether a blank answer re-prompts
     * @param initial the value the dialog pre-fills; an empty string leaves the input blank (the
     *     component and the four-argument constructor were added in 0.4.0)
     */
    public record TextField(String key, Text label, boolean required, String initial)
            implements Field {

        public TextField {
            validateKey(key);
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(initial, "initial");
        }

        /** Creates a text field without a pre-filled value. */
        public TextField(String key, Text label, boolean required) {
            this(key, label, required, "");
        }
    }

    /** A boolean toggle. */
    public record ToggleField(String key, Text label, boolean initial) implements Field {

        public ToggleField {
            validateKey(key);
            Objects.requireNonNull(label, "label");
        }
    }

    /** A numeric slider between {@code min} and {@code max}. */
    public record NumberField(
            String key, Text label, double min, double max, double step, double initial)
            implements Field {

        public NumberField {
            validateKey(key);
            Objects.requireNonNull(label, "label");
            if (!(min < max)) {
                throw new IllegalArgumentException("a number field needs min < max");
            }
            if (!(step > 0)) {
                throw new IllegalArgumentException("a number field needs a positive step");
            }
            if (initial < min || initial > max) {
                throw new IllegalArgumentException("the initial number must be within the range");
            }
        }
    }

    /** A single-choice (radio) input. */
    public record ChoiceField(String key, Text label, List<Option> options, String initial)
            implements Field {

        public ChoiceField {
            validateKey(key);
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(options, "options");
            if (options.isEmpty()) {
                throw new IllegalArgumentException("a choice field needs at least one option");
            }
            List<Option> copy = List.copyOf(options);
            if (copy.stream().map(Option::id).distinct().count() != copy.size()) {
                throw new IllegalArgumentException("choice option ids must be unique");
            }
            if (copy.stream().noneMatch(option -> option.id().equals(initial))) {
                throw new IllegalArgumentException(
                        "the initial choice must be one of the declared options");
            }
            options = copy;
        }
    }

    /** One option of a {@link ChoiceField}. */
    public record Option(String id, Text label) {

        public Option {
            validateKey(id);
            Objects.requireNonNull(label, "label");
        }
    }

    /** Builds a validated form. */
    public static final class Builder {

        private final Text title;
        private final List<Field> fields = new ArrayList<>();
        private Consumer<Map<String, String>> onSubmit = values -> {};
        private Consumer<Player> onCancel = player -> {};

        private Builder(Text title) {
            this.title = Objects.requireNonNull(title, "title");
        }

        /** Adds a free-text field; a required field rejects a blank answer. */
        public Builder text(String key, Text label, boolean required) {
            return add(new TextField(key, label, required));
        }

        /**
         * Adds a free-text field with a pre-filled value.
         *
         * @param key the answer key
         * @param label the label shown next to the input
         * @param required whether a blank answer re-prompts
         * @param initial the value the dialog pre-fills
         * @return this builder
         * @since 0.4.0
         */
        public Builder text(String key, Text label, boolean required, String initial) {
            return add(new TextField(key, label, required, initial));
        }

        /** Adds a boolean toggle. */
        public Builder toggle(String key, Text label, boolean initial) {
            return add(new ToggleField(key, label, initial));
        }

        /** Adds a numeric slider. */
        public Builder number(
                String key, Text label, double min, double max, double step, double initial) {
            return add(new NumberField(key, label, min, max, step, initial));
        }

        /** Adds a single-choice input; the answer is the selected option id. */
        public Builder choice(String key, Text label, List<Option> options, String initial) {
            return add(new ChoiceField(key, label, options, initial));
        }

        public Builder onSubmit(Consumer<Map<String, String>> action) {
            this.onSubmit = Objects.requireNonNull(action, "action");
            return this;
        }

        /**
         * Sets the action run when the player cancels the dialog.
         *
         * @param action the action, invoked with the player after the dialog closes
         * @return this builder
         * @since 0.4.0
         */
        public Builder onCancel(Consumer<Player> action) {
            this.onCancel = Objects.requireNonNull(action, "action");
            return this;
        }

        public Form build() {
            if (fields.isEmpty()) {
                throw new IllegalStateException("a form needs at least one field");
            }
            return new Form(this);
        }

        private Builder add(Field field) {
            Objects.requireNonNull(field, "field");
            for (Field existing : fields) {
                if (existing.key().equals(field.key())) {
                    throw new IllegalArgumentException("duplicate form field: " + field.key());
                }
            }
            fields.add(field);
            return this;
        }
    }

    private static void validateKey(String key) {
        Objects.requireNonNull(key, "key");
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("invalid form key: " + key);
        }
    }
}
