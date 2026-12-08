package com.ultikits.zero.game.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.kernel.text.Text;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class UiContractTest {

    @Test
    void menuValidatesRowsAndSlots() {
        Menu menu =
                Menu.builder(Text.plain("Shop"), 3)
                        .button(0, Button.of(Items.builder(Material.STONE).build(), player -> {}))
                        .build();
        assertThat(menu.rows()).isEqualTo(3);
        assertThat(menu.size()).isEqualTo(27);
        assertThat(menu.button(0)).isPresent();
        assertThat(menu.button(1)).isEmpty();
        assertThat(menu.buttons()).hasSize(1);
        assertThatThrownBy(() -> Menu.builder(Text.plain("Bad"), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Menu.builder(Text.plain("Bad"), 7))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                Menu.builder(Text.plain("Bad"), 1)
                                        .button(
                                                9,
                                                Button.of(
                                                        Items.builder(Material.STONE).build(),
                                                        p -> {})))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void menuPlacesButtonsByRowAndColumn() {
        Menu menu =
                Menu.builder(Text.plain("Grid"), 3)
                        .button(1, 4, Items.builder(Material.EMERALD).build(), player -> {})
                        .build();

        assertThat(menu.button(13)).isPresent();
        assertThat(menu.button(13).orElseThrow().keepsOpen()).isFalse();
        assertThatThrownBy(
                        () ->
                                Menu.builder(Text.plain("Grid"), 3)
                                        .button(
                                                3,
                                                0,
                                                Button.of(
                                                        Items.builder(Material.STONE).build(),
                                                        p -> {})))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("row");
        assertThatThrownBy(
                        () ->
                                Menu.builder(Text.plain("Grid"), 3)
                                        .button(
                                                0,
                                                9,
                                                Button.of(
                                                        Items.builder(Material.STONE).build(),
                                                        p -> {})))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("column");
    }

    @Test
    void fillBorderOnlyFillsTheOuterRing() {
        Menu border =
                Menu.builder(Text.plain("Grid"), 3)
                        .fillBorder(Items.builder(Material.GRAY_STAINED_GLASS_PANE).build())
                        .build();

        assertThat(border.button(0)).isPresent();
        assertThat(border.button(8)).isPresent();
        assertThat(border.button(9)).isPresent();
        assertThat(border.button(17)).isPresent();
        assertThat(border.button(18)).isPresent();
        assertThat(border.button(26)).isPresent();
        assertThat(border.button(10)).isEmpty();
        assertThat(border.button(13)).isEmpty();
        assertThat(border.button(16)).isEmpty();
        assertThat(border.button(4).orElseThrow().keepsOpen()).isTrue();

        Menu explicit =
                Menu.builder(Text.plain("Grid"), 3)
                        .button(0, Button.of(Items.builder(Material.STONE).build(), p -> {}))
                        .fillBorder(Items.builder(Material.GRAY_STAINED_GLASS_PANE).build())
                        .build();
        assertThat(explicit.button(0).orElseThrow().icon().material()).isEqualTo(Material.STONE);
        assertThat(explicit.button(1).orElseThrow().icon().material())
                .isEqualTo(Material.GRAY_STAINED_GLASS_PANE);
    }

    @Test
    void formTextFieldKeepsTheThreeArgumentConstructor() {
        Form form =
                Form.builder(Text.plain("Rename")).text("name", Text.plain("Name"), true).build();
        Form.TextField legacy = (Form.TextField) form.fields().get(0);
        assertThat(legacy.initial()).isEmpty();

        Form prefilled =
                Form.builder(Text.plain("Rename"))
                        .text("name", Text.plain("Name"), true, "Shop")
                        .build();
        assertThat(((Form.TextField) prefilled.fields().get(0)).initial()).isEqualTo("Shop");
    }

    @Test
    void menuKeepsAnOptionalCloseAction() {
        AtomicBoolean closed = new AtomicBoolean();
        Menu menu = Menu.builder(Text.plain("Shop"), 1).onClose(player -> closed.set(true)).build();

        assertThat(menu.onClose()).isPresent();
        menu.onClose().orElseThrow().accept(null);
        assertThat(closed).isTrue();
        assertThat(Menu.builder(Text.plain("Empty"), 1).build().onClose()).isEmpty();
    }

    @Test
    void refreshButtonsKeepTheMenuOpen() {
        AtomicBoolean clicked = new AtomicBoolean();
        Button button =
                Button.refresh(Items.builder(Material.STONE).build(), player -> clicked.set(true));
        assertThat(button.keepsOpen()).isTrue();
        button.click(null, ClickKind.LEFT);
        assertThat(clicked).isTrue();
        assertThat(Button.of(Items.builder(Material.STONE).build(), player -> {}).keepsOpen())
                .isFalse();
    }

    @Test
    void fillCoversEmptySlotsWithoutOverridingExplicitButtons() {
        Menu menu =
                Menu.builder(Text.plain("Fill"), 2)
                        .button(0, Button.of(Items.builder(Material.STONE).build(), player -> {}))
                        .fill(Items.builder(Material.GRAY_STAINED_GLASS_PANE).build())
                        .build();

        assertThat(menu.buttons()).hasSize(18);
        assertThat(menu.button(0).orElseThrow().icon().material()).isEqualTo(Material.STONE);
        assertThat(menu.button(1).orElseThrow().keepsOpen()).isTrue();
    }

    @Test
    void formKeepsAnOptionalCancelAction() {
        AtomicBoolean cancelled = new AtomicBoolean();
        Form form =
                Form.builder(Text.plain("Form"))
                        .text("name", Text.plain("Name"), false)
                        .onCancel(player -> cancelled.set(true))
                        .build();
        form.onCancel().accept(null);
        assertThat(cancelled).isTrue();
        assertThat(
                        Form.builder(Text.plain("Other"))
                                .text("name", Text.plain("Name"), false)
                                .build()
                                .onCancel())
                .isNotNull();
    }

    @Test
    void buttonRunsItsAction() {
        AtomicBoolean clicked = new AtomicBoolean();
        Button button =
                Button.of(Items.builder(Material.STONE).build(), player -> clicked.set(true));
        assertThat(button.icon().material()).isEqualTo(Material.STONE);
        button.click(null, ClickKind.LEFT);
        assertThat(clicked).isTrue();
    }

    @Test
    void buttonCanObserveTheClickKind() {
        AtomicReference<ClickKind> seen = new AtomicReference<>();
        Button button =
                Button.of(Items.builder(Material.STONE).build(), (player, kind) -> seen.set(kind));
        button.click(null, ClickKind.RIGHT);
        assertThat(seen).hasValue(ClickKind.RIGHT);
        assertThatThrownBy(() -> button.click(null, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void confirmBuilderKeepsLabelsAndCallbacks() {
        AtomicBoolean yes = new AtomicBoolean();
        AtomicBoolean no = new AtomicBoolean();
        Confirm confirm =
                Confirm.builder(Text.plain("Title"), Text.plain("Body"))
                        .labels(Text.plain("Yes"), Text.plain("No"))
                        .onConfirm(player -> yes.set(true))
                        .onCancel(player -> no.set(true))
                        .build();
        assertThat(confirm.title().value()).isEqualTo("Title");
        assertThat(confirm.body().value()).isEqualTo("Body");
        assertThat(confirm.confirmLabel().value()).isEqualTo("Yes");
        confirm.onConfirm().accept(null);
        confirm.onCancel().accept(null);
        assertThat(yes).isTrue();
        assertThat(no).isTrue();
        assertThatThrownBy(() -> Confirm.builder(null, Text.plain("Body")))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void formCollectsItsFields() {
        AtomicReference<Map<String, String>> submitted = new AtomicReference<>();
        Form form =
                Form.builder(Text.plain("Form"))
                        .text("name", Text.plain("Name"), true)
                        .text("note", Text.plain("Note"), false)
                        .onSubmit(submitted::set)
                        .build();
        assertThat(form.fields()).hasSize(2);
        assertThat(((Form.TextField) form.fields().get(0)).required()).isTrue();
        form.onSubmit().accept(Map.of("name", "Ada"));
        assertThat(submitted.get()).containsEntry("name", "Ada");
        assertThatThrownBy(() -> Form.builder(Text.plain("Empty")).build())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(
                        () ->
                                Form.builder(Text.plain("Bad"))
                                        .text("bad key", Text.plain("Bad"), true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                Form.builder(Text.plain("Bad"))
                                        .text("name", Text.plain("A"), true)
                                        .text("name", Text.plain("B"), true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void formSupportsTypedInputs() {
        Form form =
                Form.builder(Text.plain("Form"))
                        .toggle("enabled", Text.plain("Enabled"), true)
                        .number("amount", Text.plain("Amount"), 1, 64, 1, 8)
                        .choice(
                                "mode",
                                Text.plain("Mode"),
                                List.of(
                                        new Form.Option("buy", Text.plain("Buy")),
                                        new Form.Option("sell", Text.plain("Sell"))),
                                "buy")
                        .build();
        assertThat(form.fields()).hasSize(3);
        assertThat(form.fields().get(0)).isInstanceOf(Form.ToggleField.class);
        assertThat(form.fields().get(1)).isInstanceOf(Form.NumberField.class);
        assertThat(form.fields().get(2)).isInstanceOf(Form.ChoiceField.class);

        assertThatThrownBy(
                        () ->
                                Form.builder(Text.plain("Bad"))
                                        .number("amount", Text.plain("Amount"), 5, 1, 1, 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                Form.builder(Text.plain("Bad"))
                                        .number("amount", Text.plain("Amount"), 1, 5, 0, 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                Form.builder(Text.plain("Bad"))
                                        .choice(
                                                "mode",
                                                Text.plain("Mode"),
                                                List.of(new Form.Option("buy", Text.plain("Buy"))),
                                                "sell"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void noticeIsAPlainTextValue() {
        Notice notice = Notice.plain("Hello");
        assertThat(notice.text().value()).isEqualTo("Hello");
        assertThat(notice.text().isParsed()).isFalse();
        assertThatThrownBy(() -> new Notice(null)).isInstanceOf(NullPointerException.class);
    }
}
