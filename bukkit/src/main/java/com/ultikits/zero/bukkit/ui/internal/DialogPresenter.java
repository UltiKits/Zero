package com.ultikits.zero.bukkit.ui.internal;

import org.bukkit.entity.Player;

/**
 * The seam between {@link BukkitUiBackend} and a platform dialog API. Paper supplies the registry
 * backed presenter; tests supply a recording fake.
 *
 * <p>Implementation package. It is public so a platform dialog adapter can implement it across
 * modules; it is not part of the public contract.
 */
public interface DialogPresenter {

    /** Shows the dialog to the player. */
    void show(Player player, UiDialog dialog);

    /** Closes the player's current dialog, if any. */
    void close(Player player);
}
