package com.ultikits.zero.api.fixtures;

import org.bukkit.Bukkit;

/** Negative fixture: game code must not touch org.bukkit.Bukkit. */
public final class ApiBukkitAccessFixture {
    public int online() {
        return Bukkit.getOnlinePlayers().size();
    }
}
