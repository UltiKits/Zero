package com.ultikits.zero.bukkit.command.internal;

import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

/** The {@link Command} registered with the server for one compiled root. */
final class ZeroCommand extends Command {

    private final CompiledCommand compiled;
    private final BukkitCommandInstaller installer;
    private boolean disabled;

    ZeroCommand(CompiledCommand compiled, BukkitCommandInstaller installer) {
        super(compiled.name());
        this.compiled = compiled;
        this.installer = installer;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (disabled) {
            return false;
        }
        return installer.execute(compiled, sender, label, args);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        if (disabled) {
            return List.of();
        }
        return installer.complete(compiled, sender, args);
    }

    void disable() {
        this.disabled = true;
    }
}
