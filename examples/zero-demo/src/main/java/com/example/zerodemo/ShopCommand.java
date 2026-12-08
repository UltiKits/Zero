package com.example.zerodemo;

import com.ultikits.zero.Zero;
import com.ultikits.zero.game.item.ItemSpec;
import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.game.ui.Button;
import com.ultikits.zero.game.ui.ClickKind;
import com.ultikits.zero.game.ui.Confirm;
import com.ultikits.zero.game.ui.Menu;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.Text;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * A paginated item browser. The menu is re-rendered with {@code UiService.update}, so paging does
 * not close and reopen the inventory; a right click asks for confirmation before giving a stack.
 */
@Command(name = "shop", aliases = {"items"}, description = "Browse and take demo items")
public final class ShopCommand {

    private static final int PAGE_SIZE = 45;

    private final Zero zero;
    private final DemoConfig config;
    private final Messages messages;

    public ShopCommand(Zero zero, DemoConfig config, Messages messages) {
        this.zero = zero;
        this.config = config;
        this.messages = messages;
    }

    @Subcommand("")
    public void open(@Sender Player player) {
        show(player, 0);
    }

    private void show(Player player, int page) {
        List<Material> items = Arrays.stream(Material.values()).filter(Material::isItem).toList();
        int pages = Math.max(1, (items.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.max(0, Math.min(page, pages - 1));

        Menu.Builder builder =
                Menu.builder(
                        Text.parsed(
                                config.shopTitle() + " (" + (current + 1) + "/" + pages + ")"),
                        6);
        for (int slot = 0; slot < PAGE_SIZE; slot++) {
            int index = current * PAGE_SIZE + slot;
            if (index >= items.size()) {
                break;
            }
            Material material = items.get(index);
            ItemSpec icon =
                    Items.builder(material).name(Text.plain(pretty(material))).build();
            builder.button(
                    slot, Button.of(icon, (viewer, click) -> pick(viewer, material, click)));
        }
        builder.button(
                45,
                Button.of(
                        Items.builder(Material.ARROW).name(Text.plain("< Previous")).build(),
                        viewer -> show(viewer, current - 1)));
        builder.button(
                53,
                Button.of(
                        Items.builder(Material.SPECTRAL_ARROW).name(Text.plain("Next >")).build(),
                        viewer -> show(viewer, current + 1)));

        zero.ui().update(player, builder.build());
    }

    private void pick(Player player, Material material, ClickKind click) {
        int amount = click == ClickKind.RIGHT ? Math.min(64, material.getMaxStackSize()) : 1;
        if (amount <= 1) {
            deliver(player, material, 1);
            return;
        }
        zero.ui()
                .confirm(
                        player,
                        Confirm.builder(
                                        Text.plain("Give a stack?"),
                                        Text.plain(
                                                "Give "
                                                        + amount
                                                        + " "
                                                        + pretty(material)
                                                        + "?"))
                                .labels(Text.plain("Give"), Text.plain("Cancel"))
                                .onConfirm(viewer -> deliver(viewer, material, amount))
                                .build());
    }

    private void deliver(Player player, Material material, int amount) {
        player.getInventory().addItem(new ItemStack(material, amount));
        messages.sendActionBar(
                player, messages.key("shop.taken"), Arg.string("item", pretty(material)));
    }

    private static String pretty(Material material) {
        String name = material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
