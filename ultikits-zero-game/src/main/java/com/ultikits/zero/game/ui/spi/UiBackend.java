package com.ultikits.zero.game.ui.spi;

import com.ultikits.zero.game.ui.Confirm;
import com.ultikits.zero.game.ui.Form;
import com.ultikits.zero.game.ui.Menu;
import com.ultikits.zero.game.ui.Notice;
import java.util.Optional;
import org.bukkit.entity.Player;

/**
 * The platform port for menus, notices, confirmations and forms. The only implementation ships in
 * {@code platform.paper.ui}; other platforms can provide their own backend.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public interface UiBackend {

    void open(Player player, Menu menu);

    /**
     * Re-renders the open menu without closing it. The default implementation closes and reopens,
     * which is always correct but may flicker; a platform backend overrides it to render in place
     * when the menu size is unchanged.
     *
     * @param player the viewer
     * @param menu the new menu contents
     * @since 0.2.0
     */
    default void update(Player player, Menu menu) {
        close(player);
        open(player, menu);
    }

    void close(Player player);

    void notice(Player player, Notice notice);

    void confirm(Player player, Confirm confirm);

    void form(Player player, Form form);

    /**
     * Whether the player currently has a menu session opened by this backend.
     *
     * @param player the viewer
     * @return {@code true} while a menu session is open
     * @since 0.4.0
     */
    default boolean isOpen(Player player) {
        return false;
    }

    /**
     * The player's current menu session, or an empty optional when none is open. The returned menu
     * is the immutable value last opened or updated.
     *
     * @param player the viewer
     * @return the current menu
     * @since 0.4.0
     */
    default Optional<Menu> current(Player player) {
        return Optional.empty();
    }
}
