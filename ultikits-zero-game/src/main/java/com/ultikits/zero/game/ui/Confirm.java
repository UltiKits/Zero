package com.ultikits.zero.game.ui;

import com.ultikits.zero.kernel.text.Text;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/**
 * A two-button confirmation dialog. The backend closes the dialog before running either action.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public final class Confirm {

    private final Text title;
    private final Text body;
    private final Text confirmLabel;
    private final Text cancelLabel;
    private final Consumer<Player> onConfirm;
    private final Consumer<Player> onCancel;

    private Confirm(Builder builder) {
        this.title = builder.title;
        this.body = builder.body;
        this.confirmLabel = builder.confirmLabel;
        this.cancelLabel = builder.cancelLabel;
        this.onConfirm = builder.onConfirm;
        this.onCancel = builder.onCancel;
    }

    public static Builder builder(Text title, Text body) {
        return new Builder(title, body);
    }

    public Text title() {
        return title;
    }

    public Text body() {
        return body;
    }

    public Text confirmLabel() {
        return confirmLabel;
    }

    public Text cancelLabel() {
        return cancelLabel;
    }

    public Consumer<Player> onConfirm() {
        return onConfirm;
    }

    public Consumer<Player> onCancel() {
        return onCancel;
    }

    public static final class Builder {

        private final Text title;
        private final Text body;
        private Text confirmLabel = Text.plain("Confirm");
        private Text cancelLabel = Text.plain("Cancel");
        private Consumer<Player> onConfirm = player -> {};
        private Consumer<Player> onCancel = player -> {};

        private Builder(Text title, Text body) {
            this.title = Objects.requireNonNull(title, "title");
            this.body = Objects.requireNonNull(body, "body");
        }

        public Builder labels(Text confirmLabel, Text cancelLabel) {
            this.confirmLabel = Objects.requireNonNull(confirmLabel, "confirmLabel");
            this.cancelLabel = Objects.requireNonNull(cancelLabel, "cancelLabel");
            return this;
        }

        public Builder onConfirm(Consumer<Player> action) {
            this.onConfirm = Objects.requireNonNull(action, "action");
            return this;
        }

        public Builder onCancel(Consumer<Player> action) {
            this.onCancel = Objects.requireNonNull(action, "action");
            return this;
        }

        public Confirm build() {
            return new Confirm(this);
        }
    }
}
