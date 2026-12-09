package com.ultikits.zero.platform.paper.ui.internal;

import com.ultikits.zero.api.ui.Form;
import com.ultikits.zero.bukkit.ui.internal.UiDialog;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;

/** Converts the backend-neutral {@link UiDialog} into Paper's registry-backed dialog API. */
final class PaperDialogs {

    private static final int BODY_WIDTH = 320;
    private static final int BUTTON_WIDTH = 150;
    private static final ClickCallback.Options ONE_USE =
            ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();

    private PaperDialogs() {}

    static Dialog toDialog(UiDialog dialog) {
        Objects.requireNonNull(dialog, "dialog");
        return switch (dialog.kind()) {
            case NOTICE -> notice(dialog);
            case CONFIRM -> confirm(dialog);
            case FORM -> form(dialog);
        };
    }

    private static Dialog notice(UiDialog dialog) {
        ActionButton ok =
                ActionButton.create(
                        dialog.confirmLabel(),
                        null,
                        BUTTON_WIDTH,
                        DialogAction.customClick((response, audience) -> {}, ONE_USE));
        return Dialog.create(
                factory ->
                        factory.empty()
                                .base(base(dialog.title(), dialog.body(), List.of()))
                                .type(DialogType.notice(ok)));
    }

    private static Dialog confirm(UiDialog dialog) {
        ActionButton yes =
                ActionButton.create(
                        dialog.confirmLabel(),
                        null,
                        BUTTON_WIDTH,
                        DialogAction.customClick(
                                (response, audience) -> dialog.onConfirm().run(), ONE_USE));
        ActionButton no =
                ActionButton.create(
                        dialog.cancelLabel(),
                        null,
                        BUTTON_WIDTH,
                        DialogAction.customClick(
                                (response, audience) -> dialog.onCancel().run(), ONE_USE));
        return Dialog.create(
                factory ->
                        factory.empty()
                                .base(base(dialog.title(), dialog.body(), List.of()))
                                .type(DialogType.confirmation(yes, no)));
    }

    private static Dialog form(UiDialog dialog) {
        List<DialogInput> inputs = new ArrayList<>(dialog.fields().size());
        for (UiDialog.Field field : dialog.fields()) {
            inputs.add(input(field));
        }
        ActionButton submit =
                ActionButton.create(
                        dialog.confirmLabel(),
                        null,
                        BUTTON_WIDTH,
                        DialogAction.customClick(
                                (response, audience) -> {
                                    Map<String, String> answers = new LinkedHashMap<>();
                                    for (UiDialog.Field field : dialog.fields()) {
                                        String value = answer(dialog, field, response);
                                        if (value == null) {
                                            return;
                                        }
                                        answers.put(field.key(), value);
                                    }
                                    dialog.onSubmit().accept(Map.copyOf(answers));
                                },
                                ONE_USE));
        ActionButton cancel =
                ActionButton.create(
                        dialog.cancelLabel(),
                        null,
                        BUTTON_WIDTH,
                        DialogAction.customClick(
                                (response, audience) -> dialog.onCancel().run(), ONE_USE));
        return Dialog.create(
                factory ->
                        factory.empty()
                                .base(base(dialog.title(), Component.empty(), inputs))
                                .type(DialogType.multiAction(List.of(submit), cancel, 1)));
    }

    private static DialogInput input(UiDialog.Field field) {
        Form.Field source = field.source();
        if (source instanceof Form.TextField text) {
            return DialogInput.text(field.key(), field.label()).initial(text.initial()).build();
        }
        if (source instanceof Form.ToggleField toggle) {
            return DialogInput.bool(field.key(), field.label()).initial(toggle.initial()).build();
        }
        if (source instanceof Form.NumberField number) {
            return DialogInput.numberRange(
                            field.key(), field.label(), (float) number.min(), (float) number.max())
                    .initial((float) number.initial())
                    .step((float) number.step())
                    .build();
        }
        if (source instanceof Form.ChoiceField choice) {
            List<SingleOptionDialogInput.OptionEntry> entries =
                    new ArrayList<>(choice.options().size());
            for (int index = 0; index < choice.options().size(); index++) {
                String id = choice.options().get(index).id();
                entries.add(
                        SingleOptionDialogInput.OptionEntry.create(
                                id,
                                field.options().get(index).label(),
                                id.equals(choice.initial())));
            }
            return DialogInput.singleOption(field.key(), field.label(), entries).build();
        }
        throw new IllegalStateException("unsupported form field: " + source);
    }

    /**
     * Normalizes one answer to the string map the form callback receives. A {@code null} result
     * means a required text field is blank; the caller aborts and asks again.
     */
    private static String answer(
            UiDialog dialog, UiDialog.Field field, DialogResponseView response) {
        Form.Field source = field.source();
        if (source instanceof Form.TextField text) {
            String value = response.getText(field.key());
            if (text.required() && (value == null || value.isBlank())) {
                dialog.onMissingRequired().run();
                return null;
            }
            return value == null ? text.initial() : value;
        }
        if (source instanceof Form.ToggleField toggle) {
            Boolean value = response.getBoolean(field.key());
            return String.valueOf(value == null ? toggle.initial() : value);
        }
        if (source instanceof Form.NumberField number) {
            Float value = response.getFloat(field.key());
            return formatNumber(value == null ? number.initial() : value);
        }
        if (source instanceof Form.ChoiceField choice) {
            String value = response.getText(field.key());
            return value == null || value.isBlank() ? choice.initial() : value;
        }
        throw new IllegalStateException("unsupported form field: " + source);
    }

    private static String formatNumber(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }

    private static DialogBase base(
            Component title, Component body, List<? extends DialogInput> inputs) {
        List<DialogBody> bodies =
                body == null || body.equals(Component.empty())
                        ? List.of()
                        : List.of(DialogBody.plainMessage(body, BODY_WIDTH));
        return DialogBase.builder(Objects.requireNonNull(title, "title"))
                .body(bodies)
                .inputs(inputs)
                .build();
    }
}
