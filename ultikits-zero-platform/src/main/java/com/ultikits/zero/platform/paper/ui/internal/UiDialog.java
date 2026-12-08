package com.ultikits.zero.platform.paper.ui.internal;

import com.ultikits.zero.game.ui.Form;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;

/**
 * A backend-neutral description of the dialog the UI slice wants to show. Paper's registry-backed
 * dialog API is applied only by {@link PaperDialogPresenter}, which keeps UI behavior testable
 * without a live server.
 */
final class UiDialog {

    enum Kind {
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

    static UiDialog notice(Component title, Component body) {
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

    static UiDialog confirm(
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

    static UiDialog form(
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

    Kind kind() {
        return kind;
    }

    Component title() {
        return title;
    }

    Component body() {
        return body;
    }

    Component confirmLabel() {
        return confirmLabel;
    }

    Component cancelLabel() {
        return cancelLabel;
    }

    List<Field> fields() {
        return fields;
    }

    Consumer<Map<String, String>> onSubmit() {
        return onSubmit;
    }

    Runnable onConfirm() {
        return onConfirm;
    }

    Runnable onCancel() {
        return onCancel;
    }

    Runnable onMissingRequired() {
        return onMissingRequired;
    }

    record Field(Form.Field source, Component label, List<Option> options) {

        Field {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(label, "label");
            options = List.copyOf(Objects.requireNonNull(options, "options"));
        }

        String key() {
            return source.key();
        }
    }

    record Option(String id, Component label) {

        Option {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(label, "label");
        }
    }
}
