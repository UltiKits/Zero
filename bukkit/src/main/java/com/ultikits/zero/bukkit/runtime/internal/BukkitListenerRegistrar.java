package com.ultikits.zero.bukkit.runtime.internal;

import com.ultikits.zero.api.runtime.spi.ListenerRegistrar;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The Bukkit implementation of the per-event registration port. Each registration owns one marker
 * listener, so removing it never touches another registration; Paper and Folia share this class
 * because event registration itself is not scheduled work.
 *
 * <p>Implementation package. It is public so the Paper platform can construct it and Folia can
 * delegate to it; it is not part of the public contract.
 */
public final class BukkitListenerRegistrar implements ListenerRegistrar {

    private final JavaPlugin plugin;

    public BukkitListenerRegistrar(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public Registration register(
            Class<? extends Event> eventType,
            EventPriority priority,
            boolean ignoreCancelled,
            Consumer<Event> executor) {
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(executor, "executor");
        Listener marker = new MarkerListener();
        plugin.getServer()
                .getPluginManager()
                .registerEvent(
                        eventType,
                        marker,
                        priority,
                        (listener, event) -> executor.accept(event),
                        plugin,
                        ignoreCancelled);
        return () -> HandlerList.unregisterAll(marker);
    }

    /** A listener object without handlers: every registration gets its own instance. */
    private static final class MarkerListener implements Listener {}
}
