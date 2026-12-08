package com.ultikits.zero.game.ui;

import com.ultikits.zero.game.item.ItemSpec;
import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.kernel.text.Text;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * A chest menu split into pages: the first {@code rows - 1} rows hold the current page's entries
 * and the last row holds previous/next navigation. Navigation buttons use {@link Button#refresh}
 * and {@link UiService#update}, so changing page re-renders the open menu without closing it.
 *
 * <p>The menu is immutable; a value does not remember a page. Each viewer keeps its own page
 * because {@link #view(int, UiService)} builds a menu for one page, and the navigation buttons
 * capture the target page.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @param <T> the entry type
 * @since 0.4.0
 */
public final class PagedMenu<T> {

    private final Text title;
    private final int rows;
    private final List<T> entries;
    private final Function<T, ItemSpec> icon;
    private final BiConsumer<Player, T> onSelect;
    private final int previousSlot;
    private final ItemSpec previousIcon;
    private final int nextSlot;
    private final ItemSpec nextIcon;
    private final Consumer<Player> onClose;

    private PagedMenu(Builder<T> builder) {
        this.title = builder.title;
        this.rows = builder.rows;
        this.entries = List.copyOf(builder.entries);
        this.icon = builder.icon;
        this.onSelect = builder.onSelect;
        this.previousSlot = builder.previousSlot;
        this.previousIcon = builder.previousIcon;
        this.nextSlot = builder.nextSlot;
        this.nextIcon = builder.nextIcon;
        this.onClose = builder.onClose;
    }

    /**
     * Starts a paged menu.
     *
     * @param title the menu title
     * @param rows the row count, from 2 to 6; the last row is reserved for navigation
     * @param entries the entries, in display order
     * @param <T> the entry type
     * @return a builder
     */
    public static <T> Builder<T> builder(Text title, int rows, List<T> entries) {
        return new Builder<>(title, rows, entries);
    }

    /** The number of pages; at least one even when there are no entries. */
    public int pages() {
        return Math.max(1, (entries.size() + pageSize() - 1) / pageSize());
    }

    /** The number of content slots on one page. */
    public int pageSize() {
        return (rows - 1) * 9;
    }

    /**
     * Builds the menu for one page. A page outside the range is clamped; a single-page menu has no
     * navigation buttons.
     *
     * @param page the zero-based page requested
     * @param ui the service used by the navigation buttons to re-render in place
     * @return the menu for that page
     */
    public Menu view(int page, UiService ui) {
        Objects.requireNonNull(ui, "ui");
        int current = clamp(page);
        Menu.Builder builder = Menu.builder(title, rows);
        int first = current * pageSize();
        for (int slot = 0; slot < pageSize(); slot++) {
            int index = first + slot;
            if (index >= entries.size()) {
                break;
            }
            T entry = entries.get(index);
            builder.button(
                    slot, Button.of(icon.apply(entry), player -> onSelect.accept(player, entry)));
        }
        if (current > 0) {
            builder.button(
                    previousSlot,
                    Button.refresh(
                            previousIcon, player -> ui.update(player, view(current - 1, ui))));
        }
        if (current + 1 < pages()) {
            builder.button(
                    nextSlot,
                    Button.refresh(nextIcon, player -> ui.update(player, view(current + 1, ui))));
        }
        if (onClose != null) {
            builder.onClose(onClose);
        }
        return builder.build();
    }

    /**
     * Opens one page for the player. The page is clamped into the available range.
     *
     * @param ui the UI service
     * @param player the viewer
     * @param page the zero-based page
     */
    public void open(UiService ui, Player player, int page) {
        Objects.requireNonNull(ui, "ui");
        Objects.requireNonNull(player, "player");
        ui.open(player, view(page, ui));
    }

    private int clamp(int page) {
        return Math.max(0, Math.min(page, pages() - 1));
    }

    /** Builds a validated paged menu. */
    public static final class Builder<T> {

        private final Text title;
        private final int rows;
        private final List<T> entries;
        private Function<T, ItemSpec> icon;
        private BiConsumer<Player, T> onSelect = (player, entry) -> {};
        private int previousSlot;
        private ItemSpec previousIcon;
        private int nextSlot;
        private ItemSpec nextIcon;
        private Consumer<Player> onClose;

        private Builder(Text title, int rows, List<T> entries) {
            this.title = Objects.requireNonNull(title, "title");
            if (rows < 2 || rows > 6) {
                throw new IllegalArgumentException("a paged menu needs 2 to 6 rows");
            }
            this.rows = rows;
            this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
            this.previousSlot = (rows - 1) * 9;
            this.nextSlot = rows * 9 - 1;
            this.previousIcon = defaultIcon("Previous page");
            this.nextIcon = defaultIcon("Next page");
        }

        /** Sets the icon function for entries; required. */
        public Builder<T> icon(Function<T, ItemSpec> icon) {
            this.icon = Objects.requireNonNull(icon, "icon");
            return this;
        }

        /** Sets the action run when an entry is clicked; the menu closes first. */
        public Builder<T> onSelect(BiConsumer<Player, T> action) {
            this.onSelect = Objects.requireNonNull(action, "action");
            return this;
        }

        /**
         * Overrides the previous-page slot and icon; the default is the first slot of the last row.
         */
        public Builder<T> previous(int slot, ItemSpec icon) {
            this.previousSlot = slot;
            this.previousIcon = Objects.requireNonNull(icon, "icon");
            return this;
        }

        /** Overrides the next-page slot and icon; the default is the last slot of the last row. */
        public Builder<T> next(int slot, ItemSpec icon) {
            this.nextSlot = slot;
            this.nextIcon = Objects.requireNonNull(icon, "icon");
            return this;
        }

        /** Sets the once-per-session close action, passed through to every page. */
        public Builder<T> onClose(Consumer<Player> action) {
            this.onClose = Objects.requireNonNull(action, "action");
            return this;
        }

        public PagedMenu<T> build() {
            Objects.requireNonNull(icon, "icon");
            int content = rows * 9;
            int navigationRow = (rows - 1) * 9;
            if (previousSlot < navigationRow || previousSlot >= content) {
                throw new IllegalArgumentException(
                        "the previous slot must be in the last row of the menu");
            }
            if (nextSlot < navigationRow || nextSlot >= content) {
                throw new IllegalArgumentException(
                        "the next slot must be in the last row of the menu");
            }
            if (previousSlot == nextSlot) {
                throw new IllegalArgumentException("previous and next need different slots");
            }
            return new PagedMenu<>(this);
        }

        private static ItemSpec defaultIcon(String label) {
            return Items.builder(Material.ARROW).name(Text.plain(label)).build();
        }
    }
}
