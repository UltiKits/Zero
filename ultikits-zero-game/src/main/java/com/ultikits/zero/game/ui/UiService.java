package com.ultikits.zero.game.ui;

import com.ultikits.zero.game.ui.spi.UiBackend;
import java.util.Objects;
import org.bukkit.entity.Player;

/**
 * The injectable UI facade. Components depend on this type, not on the Paper backend.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public final class UiService {

    private final UiBackend backend;

    public UiService(UiBackend backend) {
        this.backend = Objects.requireNonNull(backend, "backend");
    }

    public void open(Player player, Menu menu) {
        backend.open(player, menu);
    }

    public void close(Player player) {
        backend.close(player);
    }

    public void notice(Player player, Notice notice) {
        backend.notice(player, notice);
    }

    public void confirm(Player player, Confirm confirm) {
        backend.confirm(player, confirm);
    }

    public void form(Player player, Form form) {
        backend.form(player, form);
    }
}
