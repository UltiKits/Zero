package com.ultikits.zero.game.ui.spi;

import com.ultikits.zero.game.ui.Confirm;
import com.ultikits.zero.game.ui.Form;
import com.ultikits.zero.game.ui.Menu;
import com.ultikits.zero.game.ui.Notice;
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

    void close(Player player);

    void notice(Player player, Notice notice);

    void confirm(Player player, Confirm confirm);

    void form(Player player, Form form);
}
