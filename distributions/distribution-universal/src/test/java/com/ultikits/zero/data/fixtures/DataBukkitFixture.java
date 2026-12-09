package com.ultikits.zero.data.fixtures;

import org.bukkit.Bukkit;

/** Negative fixture: data must not depend on Bukkit. */
public final class DataBukkitFixture {
    public Object server() {
        return Bukkit.getServer();
    }
}
