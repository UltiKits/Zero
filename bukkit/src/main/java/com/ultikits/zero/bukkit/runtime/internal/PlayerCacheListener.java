package com.ultikits.zero.bukkit.runtime.internal;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** Removes a quitting player's entries from every validated {@code @PlayerCache} field. */
public final class PlayerCacheListener implements Listener {

    private final Consumer<UUID> purge;

    public PlayerCacheListener(Consumer<UUID> purge) {
        this.purge = Objects.requireNonNull(purge, "purge");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        purge.accept(event.getPlayer().getUniqueId());
    }
}
