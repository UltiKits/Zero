package com.ultikits.zero.platform.paper.ui.internal;

import org.bukkit.entity.Player;

/** The small seam between the UI backend and Paper's dialog API; tests use a recording fake. */
interface DialogPresenter {

    void show(Player player, UiDialog dialog);

    void close(Player player);
}
