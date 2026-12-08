package com.ultikits.zero.game.ui;

import com.ultikits.zero.game.item.ItemSpec;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

/**
 * A clickable menu entry. The action runs on the server thread after the click is cancelled.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public final class Button {

    private final ItemSpec icon;
    private final Consumer<Player> action;

    private Button(ItemSpec icon, Consumer<Player> action) {
        this.icon = icon;
        this.action = action;
    }

    public static Button of(ItemSpec icon, Consumer<Player> action) {
        return new Button(
                Objects.requireNonNull(icon, "icon"), Objects.requireNonNull(action, "action"));
    }

    public ItemSpec icon() {
        return icon;
    }

    public Consumer<Player> action() {
        return action;
    }
}
