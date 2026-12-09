package com.ultikits.zero.bukkit.runtime.internal;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Shared Bukkit listener registration and logging for the Paper and Folia backends. The scheduling
 * methods stay in the subclasses because Folia forbids {@code BukkitScheduler}.
 *
 * <p>Implementation package. It is public so the Folia module can extend it; it is not part of the
 * public contract.
 */
public abstract class AbstractBukkitRuntimeBackend implements RuntimeBackend {

    protected final JavaPlugin plugin;

    protected AbstractBukkitRuntimeBackend(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public Logger logger() {
        return plugin.getLogger();
    }

    @Override
    public void registerListener(Object listener) {
        if (!(listener instanceof Listener serverListener)) {
            throw new ZeroException(
                    ErrorCode.CONTAINER_INVALID_COMPONENT,
                    "a registered listener must implement org.bukkit.event.Listener: " + listener);
        }
        plugin.getServer().getPluginManager().registerEvents(serverListener, plugin);
    }

    @Override
    public void unregisterListener(Object listener) {
        if (listener instanceof Listener serverListener) {
            HandlerList.unregisterAll(serverListener);
        }
    }
}
