package com.ultikits.zero.platform.paper.ui.internal;

import com.ultikits.zero.game.item.ItemSpec;
import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.game.runtime.Scheduler;
import com.ultikits.zero.game.ui.Button;
import com.ultikits.zero.game.ui.Confirm;
import com.ultikits.zero.game.ui.Form;
import com.ultikits.zero.game.ui.Menu;
import com.ultikits.zero.game.ui.Notice;
import com.ultikits.zero.game.ui.spi.UiBackend;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.text.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Paper backend for the UI slice: chest menus, confirmations, chat notices and chat-driven forms.
 * It registers one listener through the runtime port and removes it on shutdown.
 */
public final class PaperUiBackend implements UiBackend, Listener {

    private static final String PREFIX = "[UltiKits Zero] ";
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private final JavaPlugin plugin;
    private final RuntimeBackend backend;
    private final Scheduler scheduler;
    private final Map<UUID, MenuHolder> menus = new ConcurrentHashMap<>();
    private final Map<UUID, FormSession> forms = new ConcurrentHashMap<>();

    public PaperUiBackend(JavaPlugin plugin, RuntimeBackend backend, Scheduler scheduler) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.backend = Objects.requireNonNull(backend, "backend");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        backend.registerListener(this);
    }

    @Override
    public void open(Player player, Menu menu) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(menu, "menu");
        close(player);
        MenuHolder holder = new MenuHolder(menu);
        Inventory inventory = Bukkit.createInventory(holder, menu.size(), component(menu.title()));
        holder.inventory(inventory);
        for (int slot = 0; slot < menu.size(); slot++) {
            final int target = slot;
            menu.button(slot)
                    .ifPresent(button -> inventory.setItem(target, Items.render(button.icon())));
        }
        player.openInventory(inventory);
        menus.put(player.getUniqueId(), holder);
    }

    @Override
    public void close(Player player) {
        Objects.requireNonNull(player, "player");
        forms.remove(player.getUniqueId());
        if (menus.remove(player.getUniqueId()) != null && player.getOpenInventory() != null) {
            player.closeInventory();
        }
    }

    @Override
    public void notice(Player player, Notice notice) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(notice, "notice");
        player.sendMessage(component(notice.text()));
    }

    @Override
    public void confirm(Player player, Confirm confirm) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(confirm, "confirm");
        ItemSpec yes =
                Items.builder(Material.LIME_CONCRETE)
                        .name(confirm.confirmLabel())
                        .lore(confirm.body())
                        .build();
        ItemSpec no =
                Items.builder(Material.RED_CONCRETE)
                        .name(confirm.cancelLabel())
                        .lore(confirm.body())
                        .build();
        Menu menu =
                Menu.builder(confirm.title(), 3)
                        .button(11, Button.of(yes, value -> confirm.onConfirm().accept(value)))
                        .button(15, Button.of(no, value -> confirm.onCancel().accept(value)))
                        .build();
        open(player, menu);
    }

    @Override
    public void form(Player player, Form form) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(form, "form");
        close(player);
        FormSession session = new FormSession(form);
        forms.put(player.getUniqueId(), session);
        player.sendMessage(component(form.title()));
        prompt(player, session);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        if (!forms.containsKey(playerId)) {
            return;
        }
        event.setCancelled(true);
        String input = PlainTextComponentSerializer.plainText().serialize(event.message());
        scheduler.sync(() -> handleFormInput(playerId, input));
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getInventory())) {
            return;
        }
        holder.menu()
                .button(event.getSlot())
                .ifPresent(
                        button -> {
                            player.closeInventory();
                            try {
                                button.action().accept(player);
                            } catch (RuntimeException failure) {
                                plugin.getLogger()
                                        .log(Level.WARNING, PREFIX + "UI action failed", failure);
                            }
                        });
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder) {
            menus.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        menus.remove(playerId);
        forms.remove(playerId);
    }

    /** Unregisters the listener and drops every session. */
    public void shutdown() {
        backend.unregisterListener(this);
        menus.clear();
        forms.clear();
    }

    private void handleFormInput(UUID playerId, String input) {
        Player player = Bukkit.getPlayer(playerId);
        FormSession session = forms.get(playerId);
        if (player == null || session == null) {
            return;
        }
        Form.Field field = session.form().fields().get(session.index());
        String value = input.trim();
        if (field.required() && value.isEmpty()) {
            player.sendMessage(Component.text("This field is required."));
            prompt(player, session);
            return;
        }
        session.answers().put(field.key(), value);
        session.index(session.index() + 1);
        if (session.index() >= session.form().fields().size()) {
            forms.remove(playerId);
            session.form().onSubmit().accept(Map.copyOf(session.answers()));
            return;
        }
        prompt(player, session);
    }

    private void prompt(Player player, FormSession session) {
        Form.Field field = session.form().fields().get(session.index());
        player.sendMessage(component(field.label()).append(Component.text(": ")));
    }

    private static Component component(Text text) {
        if (text.isKey()) {
            return Component.text(text.key().orElseThrow().toString());
        }
        return text.isParsed()
                ? MINI_MESSAGE.deserialize(text.value())
                : Component.text(text.value());
    }

    private static final class MenuHolder implements InventoryHolder {

        private final Menu menu;
        private Inventory inventory;

        MenuHolder(Menu menu) {
            this.menu = menu;
        }

        Menu menu() {
            return menu;
        }

        void inventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class FormSession {

        private final Form form;
        private final Map<String, String> answers = new LinkedHashMap<>();
        private int index;

        FormSession(Form form) {
            this.form = form;
        }

        Form form() {
            return form;
        }

        Map<String, String> answers() {
            return answers;
        }

        int index() {
            return index;
        }

        void index(int index) {
            this.index = index;
        }
    }
}
