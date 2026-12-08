package com.ultikits.zero.game.ui;

import com.ultikits.zero.game.item.ItemSpec;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/**
 * A clickable menu entry. The action runs on the server thread after the click is cancelled and the
 * menu is closed.
 *
 * <p>Use {@link #of(ItemSpec, Consumer)} when every click runs the same code, or {@link
 * #of(ItemSpec, BiConsumer)} when the action depends on the {@link ClickKind} (for example a right
 * click buying a full stack).
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public final class Button {

    private final ItemSpec icon;
    private final BiConsumer<Player, ClickKind> action;

    private Button(ItemSpec icon, BiConsumer<Player, ClickKind> action) {
        this.icon = icon;
        this.action = action;
    }

    /** A button whose action runs for every click kind. */
    public static Button of(ItemSpec icon, Consumer<Player> action) {
        Objects.requireNonNull(action, "action");
        return new Button(
                Objects.requireNonNull(icon, "icon"), (player, kind) -> action.accept(player));
    }

    /**
     * A button whose action receives the click kind.
     *
     * @param icon the rendered icon
     * @param action the action, invoked with the clicking player and the click kind
     * @since 0.2.0
     */
    public static Button of(ItemSpec icon, BiConsumer<Player, ClickKind> action) {
        return new Button(
                Objects.requireNonNull(icon, "icon"), Objects.requireNonNull(action, "action"));
    }

    /** The rendered icon. */
    public ItemSpec icon() {
        return icon;
    }

    /**
     * Runs the action for one click. The UI backend calls this after it has cancelled the inventory
     * event and closed the menu.
     *
     * @param player the clicking player
     * @param kind the click kind
     * @since 0.2.0
     */
    public void click(Player player, ClickKind kind) {
        action.accept(player, Objects.requireNonNull(kind, "kind"));
    }
}
