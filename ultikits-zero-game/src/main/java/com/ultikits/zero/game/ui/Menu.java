package com.ultikits.zero.game.ui;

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

    public static Builder builder(Text title, int rows) {
        return new Builder(title, rows);
    }

    public Text title() {
        return title;
    }

    public int rows() {
        return rows;
    }

    /** The inventory size in slots. */
    public int size() {
        return rows * 9;
    }

    public Optional<Button> button(int slot) {
        return Optional.ofNullable(buttons.get(slot));
    }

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

        private Builder(Text title, int rows) {
            this.title = Objects.requireNonNull(title, "title");
            if (rows < 1 || rows > 6) {
                throw new IllegalArgumentException("a menu needs 1 to 6 rows");
            }
            this.rows = rows;
        }

        public Builder button(int slot, Button button) {
            if (slot < 0 || slot >= rows * 9) {
                throw new IllegalArgumentException("slot outside the menu: " + slot);
            }
            buttons.put(slot, Objects.requireNonNull(button, "button"));
            return this;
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

        public Menu build() {
            return new Menu(this);
        }
    }
}
