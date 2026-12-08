package com.ultikits.zero.kernel.fixtures;

import org.bukkit.Bukkit;

/** Negative fixture: kernel code must not reach the Bukkit entry point. */
public final class KernelBukkitFixture {
    public Object server() {
        return Bukkit.getServer();
    }
}
