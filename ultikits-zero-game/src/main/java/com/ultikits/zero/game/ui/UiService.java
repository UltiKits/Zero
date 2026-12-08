package com.ultikits.zero.game.ui;

import com.ultikits.zero.game.ui.spi.UiBackend;
import java.util.Objects;
import java.util.Optional;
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

    /**
     * Opens a menu. Replacing an already open menu of this backend ends the old session and invokes
     * its {@link Menu#onClose()} action before opening the new one.
     *
     * @param player the viewer
     * @param menu the menu to open
     */
    public void open(Player player, Menu menu) {
        backend.open(player, menu);
    }

    /**
     * Re-renders the menu the player currently has open, without closing it. The viewer sees the
     * new buttons in place; a different row count or no open menu falls back to {@link
     * #open(Player, Menu)}, and the inventory title cannot change without reopening.
     *
     * @param player the viewer
     * @param menu the new menu contents
     * @since 0.2.0
     */
    public void update(Player player, Menu menu) {
        backend.update(player, menu);
    }

    /**
     * Closes the player's menu session and invokes its {@link Menu#onClose()} action once.
     *
     * @param player the viewer
     */
    public void close(Player player) {
        backend.close(player);
    }

    /**
     * Whether the player currently has a menu opened by this service.
     *
     * @param player the viewer
     * @return {@code true} while a menu session is open
     * @since 0.4.0
     */
    public boolean isOpen(Player player) {
        return backend.isOpen(player);
    }

    /**
     * The player's current menu, or an empty optional when none is open.
     *
     * @param player the viewer
     * @return the menu last opened or updated for this player
     * @since 0.4.0
     */
    public Optional<Menu> current(Player player) {
        return backend.current(player);
    }

    /**
     * Shows a notice dialog: a title, a body and a single close button.
     *
     * @param player the viewer
     * @param notice the notice to show
     * @since 0.1.0
     */
    public void notice(Player player, Notice notice) {
        backend.notice(player, notice);
    }

    /**
     * Shows a confirmation dialog and runs exactly one of its callbacks: the confirm action when
     * the player accepts, the cancel action when the dialog is dismissed.
     *
     * @param player the viewer
     * @param confirm the confirmation to show
     * @since 0.1.0
     */
    public void confirm(Player player, Confirm confirm) {
        backend.confirm(player, confirm);
    }

    /**
     * Shows a form dialog. Answers are collected as strings and handed to {@link Form#onSubmit()};
     * a cancel runs {@link Form#onCancel()}, while a blank required field re-prompts.
     *
     * @param player the viewer
     * @param form the form to show
     * @since 0.1.0
     */
    public void form(Player player, Form form) {
        backend.form(player, form);
    }
}
