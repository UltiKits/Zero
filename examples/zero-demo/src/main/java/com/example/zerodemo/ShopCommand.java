package com.example.zerodemo;

import com.ultikits.zero.Zero;
import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.game.ui.PagedMenu;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.Text;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;

/**
 * A paginated item browser. {@link PagedMenu} keeps the last row for navigation and re-renders the
 * open menu in place, so paging does not close and reopen the inventory.
 */
@Command(name = "shop", aliases = {"items"}, description = "Browse and take demo items")
public final class ShopCommand {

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
        List<Material> items = Arrays.stream(Material.values()).filter(Material::isItem).toList();
        PagedMenu<Material> shop =
                PagedMenu.builder(Text.parsed(config.shopTitle()), 6, items)
                        .icon(
                                material ->
                                        Items.builder(material)
                                                .name(Text.plain(pretty(material)))
                                                // A raw component outside the controlled
                                                // allowlist; it is applied but not snapshotted.
                                                .data(
                                                        DataComponentTypes.RARITY,
                                                        ItemRarity.RARE)
                                                .build())
                        .onSelect((viewer, material) -> deliver(viewer, material, 1))
                        .build();
        zero.ui().open(player, shop.view(0, zero.ui()));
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
