package com.ultikits.zero.platform.paper.ui.internal;

import com.ultikits.zero.game.item.spi.ItemRenderer;
import com.ultikits.zero.game.runtime.Scheduler;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.game.ui.Button;
import com.ultikits.zero.game.ui.ClickKind;
import com.ultikits.zero.game.ui.Confirm;
import com.ultikits.zero.game.ui.Form;
import com.ultikits.zero.game.ui.Menu;
import com.ultikits.zero.game.ui.Notice;
import com.ultikits.zero.game.ui.spi.UiBackend;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Paper backend for the UI slice: chest menus for {@link Menu}, Paper dialogs for {@link Notice},
 * {@link Confirm} and {@link Form}, and one listener registered through the runtime port.
 */
public final class PaperUiBackend implements UiBackend, Listener {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final JavaPlugin plugin;
    private final RuntimeBackend backend;
    private final Scheduler scheduler;
    private final Messages messages;
    private final ItemRenderer itemRenderer;
    private final DialogPresenter dialogs;
    private final Map<UUID, MenuHolder> menus = new ConcurrentHashMap<>();
    private volatile boolean running = true;

    public PaperUiBackend(
            JavaPlugin plugin,
            RuntimeBackend backend,
            Scheduler scheduler,
            Messages messages,
            ItemRenderer itemRenderer) {
        this(plugin, backend, scheduler, messages, itemRenderer, new PaperDialogPresenter());
    }

    PaperUiBackend(
            JavaPlugin plugin,
            RuntimeBackend backend,
            Scheduler scheduler,
            Messages messages,
            ItemRenderer itemRenderer,
            DialogPresenter dialogs) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.backend = Objects.requireNonNull(backend, "backend");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.itemRenderer = Objects.requireNonNull(itemRenderer, "itemRenderer");
        this.dialogs = Objects.requireNonNull(dialogs, "dialogs");
        backend.registerListener(this);
    }

    @Override
    public void open(Player player, Menu menu) {
        openInternal(player, menu, true);
    }

    private void openInternal(Player player, Menu menu, boolean notifyOld) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(menu, "menu");
        closeSession(player, notifyOld);
        MenuHolder holder = new MenuHolder(this, menu);
        Inventory inventory =
                Bukkit.createInventory(holder, menu.size(), messages.render(player, menu.title()));
        holder.inventory(inventory);
        for (int slot = 0; slot < menu.size(); slot++) {
            final int target = slot;
            menu.button(slot)
                    .ifPresent(
                            button ->
                                    inventory.setItem(
                                            target, itemRenderer.render(button.icon(), player)));
        }
        player.openInventory(inventory);
        menus.put(player.getUniqueId(), holder);
    }

    @Override
    public void update(Player player, Menu menu) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(menu, "menu");
        MenuHolder holder = menus.get(player.getUniqueId());
        if (holder == null || holder.menu().size() != menu.size()) {
            openInternal(player, menu, false);
            return;
        }
        holder.menu(menu);
        Inventory inventory = holder.getInventory();
        for (int slot = 0; slot < menu.size(); slot++) {
            Button button = menu.button(slot).orElse(null);
            if (button == null) {
                inventory.clear(slot);
            } else {
                inventory.setItem(slot, itemRenderer.render(button.icon(), player));
            }
        }
    }

    @Override
    public void close(Player player) {
        closeSession(player, true);
    }

    @Override
    public boolean isOpen(Player player) {
        Objects.requireNonNull(player, "player");
        return menus.containsKey(player.getUniqueId());
    }

    @Override
    public java.util.Optional<Menu> current(Player player) {
        Objects.requireNonNull(player, "player");
        MenuHolder holder = menus.get(player.getUniqueId());
        return holder == null ? java.util.Optional.empty() : java.util.Optional.of(holder.menu());
    }

    private void closeSession(Player player, boolean notifyClose) {
        Objects.requireNonNull(player, "player");
        MenuHolder holder = menus.remove(player.getUniqueId());
        if (holder != null && player.getOpenInventory() != null) {
            Inventory open = player.getOpenInventory().getTopInventory();
            if (open != null && open.getHolder() == holder) {
                player.closeInventory();
            }
        }
        dialogs.close(player);
        if (holder != null && notifyClose) {
            holder.notifyClose(player);
        }
    }

    @Override
    public void notice(Player player, Notice notice) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(notice, "notice");
        if (!running) {
            return;
        }
        dialogs.show(
                player, UiDialog.notice(Component.empty(), messages.render(player, notice.text())));
    }

    @Override
    public void confirm(Player player, Confirm confirm) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(confirm, "confirm");
        if (!running) {
            return;
        }
        dialogs.show(
                player,
                UiDialog.confirm(
                        messages.render(player, confirm.title()),
                        messages.render(player, confirm.body()),
                        messages.render(player, confirm.confirmLabel()),
                        messages.render(player, confirm.cancelLabel()),
                        () -> {
                            if (!running) {
                                return;
                            }
                            runSafely(() -> confirm.onConfirm().accept(player), "confirmation");
                        },
                        () -> {
                            if (!running) {
                                return;
                            }
                            runSafely(() -> confirm.onCancel().accept(player), "cancellation");
                        }));
    }

    @Override
    public void form(Player player, Form form) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(form, "form");
        if (!running) {
            return;
        }
        List<UiDialog.Field> fields = new ArrayList<>(form.fields().size());
        for (Form.Field field : form.fields()) {
            List<UiDialog.Option> options = List.of();
            if (field instanceof Form.ChoiceField choice) {
                List<UiDialog.Option> rendered = new ArrayList<>(choice.options().size());
                for (Form.Option option : choice.options()) {
                    rendered.add(
                            new UiDialog.Option(
                                    option.id(), messages.render(player, option.label())));
                }
                options = rendered;
            }
            fields.add(new UiDialog.Field(field, messages.render(player, field.label()), options));
        }
        dialogs.show(
                player,
                UiDialog.form(
                        messages.render(player, form.title()),
                        fields,
                        answers -> {
                            if (!running) {
                                return;
                            }
                            runSafely(() -> form.onSubmit().accept(answers), "form");
                        },
                        () -> {
                            if (!running) {
                                return;
                            }
                            runSafely(() -> form.onCancel().accept(player), "form cancellation");
                        },
                        () -> form(player, form)));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)
                || holder.owner() != this) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getInventory())) {
            return;
        }
        ClickKind kind = clickKind(event.getClick());
        holder.menu()
                .button(event.getSlot())
                .ifPresent(
                        button -> {
                            if (button.keepsOpen()) {
                                runSafely(() -> button.click(player, kind), "menu action");
                                if (player.getOpenInventory().getTopInventory().getHolder()
                                        == holder) {
                                    player.updateInventory();
                                }
                                return;
                            }
                            player.closeInventory();
                            runSafely(() -> button.click(player, kind), "menu action");
                        });
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder holder
                && holder.owner() == this
                && event.getPlayer() instanceof Player player
                && menus.remove(player.getUniqueId(), holder)) {
            holder.notifyClose(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        MenuHolder holder = menus.remove(event.getPlayer().getUniqueId());
        if (holder != null) {
            holder.notifyClose(event.getPlayer());
        }
        dialogs.close(event.getPlayer());
    }

    /** Unregisters the listener and drops every session. */
    public void shutdown() {
        running = false;
        backend.unregisterListener(this);
        menus.clear();
    }

    private static ClickKind clickKind(ClickType type) {
        return switch (type) {
            case LEFT -> ClickKind.LEFT;
            case RIGHT -> ClickKind.RIGHT;
            case SHIFT_LEFT -> ClickKind.SHIFT_LEFT;
            case SHIFT_RIGHT -> ClickKind.SHIFT_RIGHT;
            case MIDDLE -> ClickKind.MIDDLE;
            case DOUBLE_CLICK -> ClickKind.DOUBLE_CLICK;
            default -> ClickKind.OTHER;
        };
    }

    private void runSafely(Runnable action, String description) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            plugin.getLogger()
                    .log(Level.WARNING, PREFIX + "UI " + description + " failed", failure);
        }
    }

    private static final class MenuHolder implements InventoryHolder {

        private final PaperUiBackend owner;
        private Menu menu;
        private Inventory inventory;
        private boolean closeNotified;

        private MenuHolder(PaperUiBackend owner, Menu menu) {
            this.owner = owner;
            this.menu = menu;
        }

        private PaperUiBackend owner() {
            return owner;
        }

        private Menu menu() {
            return menu;
        }

        private void menu(Menu menu) {
            this.menu = menu;
        }

        private void inventory(Inventory inventory) {
            this.inventory = inventory;
        }

        private void notifyClose(Player player) {
            if (closeNotified) {
                return;
            }
            closeNotified = true;
            menu.onClose()
                    .ifPresent(
                            action -> owner.runSafely(() -> action.accept(player), "menu close"));
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
