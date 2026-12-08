package com.ultikits.zero.platform.data.json;

import org.bukkit.Bukkit;

/** Negative fixture: platform.data must not depend on Bukkit. */
public final class PlatformDataBukkitFixture {
    public Object server() {
        return Bukkit.getServer();
    }
}
