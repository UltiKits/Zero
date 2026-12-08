package com.ultikits.zero.game.ui;

import com.ultikits.zero.game.item.ItemSpec;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/**
 * A clickable menu entry. The action runs on the server thread after the click is cancelled.
 *
 * <p>{@link #of(ItemSpec, Consumer)} closes the inventory before the action runs, which is the safe
 * default for an action that opens another menu or changes server state. {@link #refresh(ItemSpec,
 * Consumer)} keeps the inventory open and is intended for actions that call {@link
 * UiService#update(Player, Menu)} in place, such as a page navigation button.
 *
 * <p>Use the {@link ClickKind} overloads when the action depends on the mouse button.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public final class Button {

    private final ItemSpec icon;
    private final BiConsumer<Player, ClickKind> action;
    private final boolean keepsOpen;

    private Button(ItemSpec icon, BiConsumer<Player, ClickKind> action, boolean keepsOpen) {
        this.icon = icon;
        this.action = action;
        this.keepsOpen = keepsOpen;
    }

    /** A button whose action runs after the menu is closed. */
    public static Button of(ItemSpec icon, Consumer<Player> action) {
        Objects.requireNonNull(action, "action");
        return new Button(
                Objects.requireNonNull(icon, "icon"),
                (player, kind) -> action.accept(player),
                false);
    }

    /**
     * A button whose action receives the click kind and runs after the menu is closed.
     *
     * @param icon the rendered icon
     * @param action the action, invoked with the clicking player and the click kind
     * @since 0.2.0
     */
    public static Button of(ItemSpec icon, BiConsumer<Player, ClickKind> action) {
        return new Button(
                Objects.requireNonNull(icon, "icon"),
                Objects.requireNonNull(action, "action"),
                false);
    }

    /**
     * A button that keeps the menu open while its action runs. The action can call {@link
     * UiService#update(Player, Menu)} to re-render the open menu without a close/open flash.
     *
     * @param icon the rendered icon
     * @param action the action, invoked with the clicking player while the menu is open
     * @return the refreshing button
     * @since 0.4.0
     */
    public static Button refresh(ItemSpec icon, Consumer<Player> action) {
        Objects.requireNonNull(action, "action");
        return new Button(
                Objects.requireNonNull(icon, "icon"),
                (player, kind) -> action.accept(player),
                true);
    }

    /**
     * A refreshing button whose action receives the click kind.
     *
     * @param icon the rendered icon
     * @param action the action, invoked with the clicking player and the click kind
     * @return the refreshing button
     * @since 0.4.0
     */
    public static Button refresh(ItemSpec icon, BiConsumer<Player, ClickKind> action) {
        return new Button(
                Objects.requireNonNull(icon, "icon"),
                Objects.requireNonNull(action, "action"),
                true);
    }

    /** The rendered icon. */
    public ItemSpec icon() {
        return icon;
    }

    /**
     * Whether the menu stays open while this button's action runs.
     *
     * @return {@code true} for a button created with {@link #refresh}
     * @since 0.4.0
     */
    public boolean keepsOpen() {
        return keepsOpen;
    }

    /**
     * Runs the action for one click. The UI backend calls this after it has cancelled the inventory
     * event; it closes the menu first unless {@link #keepsOpen()} is {@code true}.
     *
     * @param player the clicking player
     * @param kind the click kind
     * @since 0.2.0
     */
    public void click(Player player, ClickKind kind) {
        action.accept(player, Objects.requireNonNull(kind, "kind"));
    }
}
