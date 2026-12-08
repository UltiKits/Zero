package com.ultikits.zero.platform.paper.runtime.internal;

import com.ultikits.zero.kernel.runtime.internal.PlayerCacheRegistry;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** Removes a quitting player's entries from every validated {@code @PlayerCache} field. */
public final class PlayerCacheListener implements Listener {

    private final PlayerCacheRegistry registry;
    private final Logger logger;

    public PlayerCacheListener(PlayerCacheRegistry registry, Logger logger) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        registry.purge(event.getPlayer().getUniqueId(), logger);
    }
}
