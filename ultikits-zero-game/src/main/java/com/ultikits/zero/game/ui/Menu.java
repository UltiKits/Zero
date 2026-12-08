package com.ultikits.zero.game.ui;

import com.ultikits.zero.game.item.ItemSpec;
import com.ultikits.zero.kernel.text.Text;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/**
 * An immutable chest menu: a title, one to six rows and buttons keyed by slot. The Paper backend
 * renders it into a server inventory; no server type appears here.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} when opened.
 *
 * @since 0.1.0
 */
public final class Menu {

    private final Text title;
    private final int rows;
    private final Map<Integer, Button> buttons;
    private final Consumer<Player> closeAction;

    private Menu(Builder builder) {
        this.title = builder.title;
        this.rows = builder.rows;
        this.buttons = Map.copyOf(builder.buttons);
        this.closeAction = builder.closeAction;
    }

    /**
     * Starts building a menu.
     *
     * @param title the inventory title
     * @param rows the number of rows, from 1 to 6
     * @return a new builder
     */
    public static Builder builder(Text title, int rows) {
        return new Builder(title, rows);
    }

    /** The inventory title. */
    public Text title() {
        return title;
    }

    /** The number of rows. */
    public int rows() {
        return rows;
    }

    /** The inventory size in slots. */
    public int size() {
        return rows * 9;
    }

    /**
     * The button in a slot.
     *
     * @param slot the slot index, {@code row * 9 + column}
     * @return the button, or an empty optional when the slot is empty
     */
    public Optional<Button> button(int slot) {
        return Optional.ofNullable(buttons.get(slot));
    }

    /** Every registered button, in registration order. */
    public List<Button> buttons() {
        return List.copyOf(buttons.values());
    }

    /**
     * The action invoked once when this menu session closes on the server.
     *
     * @return the close action, or an empty optional when none was configured
     * @since 0.3.0
     */
    public Optional<Consumer<Player>> onClose() {
        return Optional.ofNullable(closeAction);
    }

    /** Builds a validated menu. */
    public static final class Builder {

        private final Text title;
        private final int rows;
        private final Map<Integer, Button> buttons = new LinkedHashMap<>();
        private Consumer<Player> closeAction;
        private ItemSpec fill;
        private ItemSpec border;

        private Builder(Text title, int rows) {
            this.title = Objects.requireNonNull(title, "title");
            if (rows < 1 || rows > 6) {
                throw new IllegalArgumentException("a menu needs 1 to 6 rows");
            }
            this.rows = rows;
        }

        /**
         * Registers a button in a slot.
         *
         * @param slot the slot index, {@code row * 9 + column}
         * @param button the button
         * @return this builder
         */
        public Builder button(int slot, Button button) {
            if (slot < 0 || slot >= rows * 9) {
                throw new IllegalArgumentException("slot outside the menu: " + slot);
            }
            buttons.put(slot, Objects.requireNonNull(button, "button"));
            return this;
        }

        /**
         * Registers a button by row and column instead of a raw slot index.
         *
         * @param row the row, from 0 to {@code rows - 1}
         * @param column the column, from 0 to 8
         * @param button the button
         * @return this builder
         * @throws IllegalArgumentException when the position is outside the menu
         * @since 0.4.0
         */
        public Builder button(int row, int column, Button button) {
            return button(slotOf(row, column), button);
        }

        /**
         * Registers a click action at a row and column without building a {@link Button} first. The
         * button closes the menu before its action runs, exactly like {@link Button#of}.
         *
         * @param row the row, from 0 to {@code rows - 1}
         * @param column the column, from 0 to 8
         * @param icon the rendered icon
         * @param action the action run after the menu closes
         * @return this builder
         * @throws IllegalArgumentException when the position is outside the menu
         * @since 0.4.0
         */
        public Builder button(int row, int column, ItemSpec icon, Consumer<Player> action) {
            return button(slotOf(row, column), Button.of(icon, action));
        }

        /**
         * Registers one action for the end of this menu session. It runs when the player closes the
         * inventory, quits, or the plugin closes the menu explicitly; it does not run for the
         * in-place refresh performed by {@code UiService.update}.
         *
         * @param action the action invoked with the player whose session ended
         * @return this builder
         * @since 0.3.0
         */
        public Builder onClose(Consumer<Player> action) {
            this.closeAction = Objects.requireNonNull(action, "action");
            return this;
        }

        /**
         * Fills every slot that has no explicit button with an inert icon. The fill buttons keep
         * the menu open when clicked; an explicit button always wins.
         *
         * @param icon the fill icon
         * @return this builder
         * @since 0.4.0
         */
        public Builder fill(ItemSpec icon) {
            this.fill = Objects.requireNonNull(icon, "icon");
            return this;
        }

        /**
         * Fills the outer ring of the menu: the first and last row plus the first and last column.
         * Border buttons are inert and keep the menu open; an explicit button always wins. When
         * both {@link #fill} and this method are used, the border wins on the perimeter.
         *
         * @param icon the border icon
         * @return this builder
         * @since 0.4.0
         */
        public Builder fillBorder(ItemSpec icon) {
            this.border = Objects.requireNonNull(icon, "icon");
            return this;
        }

        public Menu build() {
            if (fill != null) {
                for (int slot = 0; slot < rows * 9; slot++) {
                    buttons.putIfAbsent(slot, Button.refresh(fill, player -> {}));
                }
            }
            if (border != null) {
                for (int row = 0; row < rows; row++) {
                    for (int column = 0; column < 9; column++) {
                        if (row == 0 || row == rows - 1 || column == 0 || column == 8) {
                            buttons.putIfAbsent(
                                    row * 9 + column, Button.refresh(border, player -> {}));
                        }
                    }
                }
            }
            return new Menu(this);
        }

        private int slotOf(int row, int column) {
            if (row < 0 || row >= rows) {
                throw new IllegalArgumentException("row outside the menu: " + row);
            }
            if (column < 0 || column > 8) {
                throw new IllegalArgumentException("column must be between 0 and 8: " + column);
            }
            return row * 9 + column;
        }
    }
}
