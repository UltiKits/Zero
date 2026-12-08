package com.example.zerodemo;

import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.command.annotation.Sender;
import com.ultikits.zero.kernel.command.annotation.Subcommand;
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
    public void spawn(@Sender Player player) {
        player.teleport(player.getWorld().getSpawnLocation());
        messages.send(player, messages.key("spawn.success"));
        player.sendMessage(net.kyori.adventure.text.Component.text(config.greeting()));
    }
}
