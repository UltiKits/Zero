package com.ultikits.zero.bukkit.ui.internal;

import com.ultikits.zero.api.ui.Form;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;

/**
 * A backend-neutral description of the dialog the UI slice wants to show. A platform presenter
 * applies it to the server's dialog API, which keeps UI behavior testable without a live server.
 *
 * <p>Implementation package. It is public so a platform dialog adapter can read it across modules;
 * it is not part of the public contract.
 */
public final class UiDialog {

    public enum Kind {
        NOTICE,
        CONFIRM,
        FORM
    }

    private final Kind kind;
    private final Component title;
    private final Component body;
    private final Component confirmLabel;
    private final Component cancelLabel;
    private final List<Field> fields;
    private final Consumer<Map<String, String>> onSubmit;
    private final Runnable onConfirm;
    private final Runnable onCancel;
    private final Runnable onMissingRequired;

    private UiDialog(
            Kind kind,
            Component title,
            Component body,
            Component confirmLabel,
            Component cancelLabel,
            List<Field> fields,
            Consumer<Map<String, String>> onSubmit,
            Runnable onConfirm,
            Runnable onCancel,
            Runnable onMissingRequired) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.title = Objects.requireNonNull(title, "title");
        this.body = Objects.requireNonNull(body, "body");
        this.confirmLabel = confirmLabel;
        this.cancelLabel = cancelLabel;
        this.fields = List.copyOf(fields);
        this.onSubmit = onSubmit;
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
        this.onMissingRequired = onMissingRequired;
    }

    public static UiDialog notice(Component title, Component body) {
        return new UiDialog(
                Kind.NOTICE,
                title,
                body,
                Component.text("OK"),
                null,
                List.of(),
                null,
                () -> {},
                () -> {},
                () -> {});
    }

    public static UiDialog confirm(
            Component title,
            Component body,
            Component confirmLabel,
            Component cancelLabel,
            Runnable onConfirm,
            Runnable onCancel) {
        return new UiDialog(
                Kind.CONFIRM,
                title,
                body,
                confirmLabel,
                cancelLabel,
                List.of(),
                null,
                onConfirm,
                onCancel,
                () -> {});
    }

    public static UiDialog form(
            Component title,
            List<Field> fields,
            Consumer<Map<String, String>> onSubmit,
            Runnable onCancel,
            Runnable onMissingRequired) {
        return new UiDialog(
                Kind.FORM,
                title,
                Component.empty(),
                Component.text("Submit"),
                Component.text("Cancel"),
                fields,
                onSubmit,
                null,
                onCancel,
                onMissingRequired);
    }

    public Kind kind() {
        return kind;
    }

    public Component title() {
        return title;
    }

    public Component body() {
        return body;
    }

    public Component confirmLabel() {
        return confirmLabel;
    }

    public Component cancelLabel() {
        return cancelLabel;
    }

    public List<Field> fields() {
        return fields;
    }

    public Consumer<Map<String, String>> onSubmit() {
        return onSubmit;
    }

    public Runnable onConfirm() {
        return onConfirm;
    }

    public Runnable onCancel() {
        return onCancel;
    }

    public Runnable onMissingRequired() {
        return onMissingRequired;
    }

    public record Field(Form.Field source, Component label, List<Option> options) {

        public Field {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(label, "label");
            options = List.copyOf(Objects.requireNonNull(options, "options"));
        }

        public String key() {
            return source.key();
        }
    }

    public record Option(String id, Component label) {

        public Option {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(label, "label");
        }
    }
}
