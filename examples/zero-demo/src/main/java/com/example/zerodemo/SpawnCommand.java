package com.example.zerodemo;

import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Cooldown;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
import com.ultikits.zero.kernel.text.Text;
import org.bukkit.entity.Player;

@Command(name = "spawn", aliases = "hub", description = "Teleport to the world spawn")
public final class SpawnCommand {

    private final DemoConfig config;
    private final Messages messages;

    public SpawnCommand(DemoConfig config, Messages messages) {
        this.config = config;
        this.messages = messages;
    }

    @Subcommand("")
    @Cooldown(3)
    public void spawn(Player player) {
        player.teleport(player.getWorld().getSpawnLocation());
        messages.send(player, messages.key("spawn.success"));
        messages.send(player, Text.parsed(config.greeting()));
    }
}
