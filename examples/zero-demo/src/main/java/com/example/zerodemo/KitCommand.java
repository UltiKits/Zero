package com.example.zerodemo;

import com.ultikits.zero.Zero;
import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.data.Query;
import java.util.Optional;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

@Command(name = "kit", description = "Save and restore the item in your hand")
public final class KitCommand {

    private final Zero zero;
    private final Messages messages;

    public KitCommand(Zero zero, Messages messages) {
        this.zero = zero;
        this.messages = messages;
    }

    @Subcommand("save")
    public void save(@Sender Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType().isAir()) {
            messages.send(player, messages.key("kit.empty"));
            return;
        }
        zero.data(Kit.class)
                .save(new Kit(player.getUniqueId().toString(), Items.encode(held)));
        messages.send(player, messages.key("kit.saved"));
    }

    @Subcommand("give")
    public void give(@Sender Player player) {
        String owner = player.getUniqueId().toString();
        Optional<Kit> kit = zero.data(Kit.class).findFirst(Query.where("owner", owner));
        if (kit.isEmpty()) {
            messages.send(player, messages.key("kit.missing"));
            return;
        }
        player.getInventory().addItem(Items.decode(kit.get().icon()));
        messages.send(player, messages.key("kit.given"));
        // Titles go through the same catalog and locale chain as chat and the action bar.
        messages.sendTitle(
                player, messages.key("kit.title"), messages.key("kit.subtitle"));
    }
}
