package com.ultikits.zero.platform.paper.ui.internal;

import java.util.Objects;
import org.bukkit.entity.Player;

/** Shows dialogs through {@link Player#showDialog(DialogLike)}. */
final class PaperDialogPresenter implements DialogPresenter {

    @Override
    public void show(Player player, UiDialog dialog) {
        player.showDialog(PaperDialogs.toDialog(Objects.requireNonNull(dialog, "dialog")));
    }

    @Override
    public void close(Player player) {
        player.closeDialog();
    }
}
