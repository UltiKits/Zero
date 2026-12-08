package com.ultikits.zero.game.fixtures;

import org.bukkit.Bukkit;

/** Negative fixture: game code must not touch org.bukkit.Bukkit. */
public final class GameBukkitAccessFixture {
    public int online() {
        return Bukkit.getOnlinePlayers().size();
    }
}
