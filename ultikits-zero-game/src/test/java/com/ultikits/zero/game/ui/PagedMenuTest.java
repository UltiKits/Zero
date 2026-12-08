package com.ultikits.zero.game.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.game.ui.spi.UiBackend;
import com.ultikits.zero.kernel.text.Text;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class PagedMenuTest {

    private final RecordingBackend backend = new RecordingBackend();
    private final UiService ui = new UiService(backend);

    @Test
    void pagesAreDerivedFromTheContentRows() {
        assertThat(menu(2, 12).pages()).isEqualTo(2);
        assertThat(menu(2, 9).pages()).isEqualTo(1);
        assertThat(menu(3, 12).pages()).isEqualTo(1);
        assertThat(menu(2, 0).pages()).isEqualTo(1);
        assertThat(menu(2, 12).pageSize()).isEqualTo(9);
    }

    @Test
    void aPageRendersItsSliceAndItsNavigation() {
        PagedMenu<String> paged = menu(2, 12);

        Menu first = paged.view(0, ui);
        assertThat(first.button(0)).isPresent();
        assertThat(first.button(8)).isPresent();
        assertThat(first.button(9)).isEmpty();
        assertThat(first.button(17)).isPresent();

        Menu second = paged.view(1, ui);
        assertThat(second.button(0)).isPresent();
        assertThat(second.button(3)).isEmpty();
        assertThat(second.button(9)).isPresent();
        assertThat(second.button(17)).isEmpty();
    }

    @Test
    void navigationUpdatesTheOpenMenuInPlace() {
        PagedMenu<String> paged = menu(2, 12);
        ui.open(null, paged.view(0, ui));
        assertThat(backend.opens).isEqualTo(1);

        paged.view(0, ui).button(17).orElseThrow().click(null, ClickKind.LEFT);
        assertThat(backend.updates).isEqualTo(1);
        assertThat(backend.current.button(0).orElseThrow().icon().material()).isNotNull();

        Menu page = backend.current;
        assertThat(page.button(17)).isEmpty();
        assertThat(page.button(9)).isPresent();
    }

    @Test
    void pagesAreClampedAndEmptyEntriesStillRender() {
        PagedMenu<String> paged = menu(2, 12);
        assertThat(paged.view(-5, ui).button(0)).isPresent();
        assertThat(paged.view(99, ui).button(0)).isPresent();
        assertThat(paged.view(99, ui).button(17)).isEmpty();

        Menu empty = menu(2, 0).view(0, ui);
        assertThat(empty.buttons()).isEmpty();

        AtomicReference<String> selected = new AtomicReference<>();
        PagedMenu<String> selectable =
                PagedMenu.<String>builder(Text.plain("Shop"), 2, List.of("a", "b"))
                        .icon(entry -> Items.builder(Material.STONE).build())
                        .onSelect((player, entry) -> selected.set(entry))
                        .build();
        selectable.view(0, ui).button(1).orElseThrow().click(null, ClickKind.LEFT);
        assertThat(selected).hasValue("b");
    }

    @Test
    void closeActionTravelsWithEveryPage() {
        boolean[] closed = {false};
        PagedMenu<String> paged =
                PagedMenu.<String>builder(Text.plain("Shop"), 2, List.of("a"))
                        .icon(entry -> Items.builder(Material.STONE).build())
                        .onClose(player -> closed[0] = true)
                        .build();
        paged.view(0, ui).onClose().orElseThrow().accept(null);
        assertThat(closed[0]).isTrue();
    }

    @Test
    void theBuilderValidatesItsShape() {
        assertThatThrownBy(() -> PagedMenu.builder(Text.plain("Bad"), 1, List.of("a")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PagedMenu.builder(Text.plain("Bad"), 7, List.of("a")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PagedMenu.builder(Text.plain("Bad"), 2, List.of("a")).build())
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                PagedMenu.<String>builder(Text.plain("Bad"), 2, List.of("a"))
                                        .icon(entry -> Items.builder(Material.STONE).build())
                                        .previous(0, Items.builder(Material.ARROW).build())
                                        .build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                PagedMenu.<String>builder(Text.plain("Bad"), 2, List.of("a"))
                                        .icon(entry -> Items.builder(Material.STONE).build())
                                        .previous(9, Items.builder(Material.ARROW).build())
                                        .next(9, Items.builder(Material.ARROW).build())
                                        .build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    private PagedMenu<String> menu(int rows, int entries) {
        List<String> values =
                java.util.stream.IntStream.range(0, entries)
                        .mapToObj(index -> "entry-" + index)
                        .toList();
        return PagedMenu.<String>builder(Text.plain("Paged"), rows, values)
                .icon(entry -> Items.builder(Material.STONE).build())
                .build();
    }

    private static final class RecordingBackend implements UiBackend {

        private Menu current;
        private int opens;
        private int updates;

        @Override
        public void open(Player player, Menu menu) {
            current = menu;
            opens++;
        }

        @Override
        public void update(Player player, Menu menu) {
            current = menu;
            updates++;
        }

        @Override
        public void close(Player player) {
            current = null;
        }

        @Override
        public void notice(Player player, Notice notice) {}

        @Override
        public void confirm(Player player, Confirm confirm) {}

        @Override
        public void form(Player player, Form form) {}

        @Override
        public boolean isOpen(Player player) {
            return current != null;
        }

        @Override
        public Optional<Menu> current(Player player) {
            return Optional.ofNullable(current);
        }
    }
}
