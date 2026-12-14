package com.example.zerodemo;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.item.Items;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.text.Text;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;

/**
 * A console-runnable smoke check used by the real Paper CI job. It exercises commands, messages,
 * data and items without needing a player client.
 */
@Command(name = "zero-smoke", description = "Run the UltiKits Zero smoke check")
public final class SmokeCommand {

    private final Zero zero;

    public SmokeCommand(Zero zero) {
        this.zero = zero;
    }

    @Subcommand("")
    public void run(@Sender CommandSender sender) {
        Repository<SmokeEntity, String> repository = zero.data(SmokeEntity.class);
        SmokeEntity saved = repository.save(new SmokeEntity("paper"));
        if (!repository.find(saved.id()).isPresent()) {
            throw new IllegalStateException("data round-trip failed");
        }
        ItemStack stack =
                Items.render(Items.builder(Material.STONE).name(Text.plain("Smoke")).build());
        if (stack.getType() != Material.STONE) {
            throw new IllegalStateException("item rendering failed");
        }
        int online = zero.selection().onlinePlayers().count();
        sender.sendMessage("ZERO-SMOKE OK selection=" + online);
        zero.logger().info("ZERO-SMOKE OK selection=" + online);
    }
}
