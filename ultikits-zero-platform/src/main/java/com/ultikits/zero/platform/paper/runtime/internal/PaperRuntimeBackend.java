package com.ultikits.zero.platform.paper.runtime.internal;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;

/** Paper implementation of the runtime port: scheduling, listener registration and logging. */
public final class PaperRuntimeBackend implements RuntimeBackend {

    private final JavaPlugin plugin;

    public PaperRuntimeBackend(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public Logger logger() {
        return plugin.getLogger();
    }

    @Override
    public boolean isGlobalThread() {
        return plugin.getServer().isPrimaryThread();
    }

    @Override
    public TaskHandle schedule(long delayTicks, long periodTicks, boolean async, Runnable action) {
        Objects.requireNonNull(action, "action");
        if (delayTicks < 0 || periodTicks < 0) {
            throw new IllegalArgumentException("Tick delays and periods must not be negative");
        }
        BukkitScheduler scheduler = plugin.getServer().getScheduler();
        BukkitTask task;
        if (periodTicks == 0) {
            task =
                    async
                            ? scheduler.runTaskLaterAsynchronously(plugin, action, delayTicks)
                            : scheduler.runTaskLater(plugin, action, delayTicks);
        } else {
            task =
                    async
                            ? scheduler.runTaskTimerAsynchronously(
                                    plugin, action, delayTicks, periodTicks)
                            : scheduler.runTaskTimer(plugin, action, delayTicks, periodTicks);
        }
        return new BukkitTaskHandle(task);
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

    private record BukkitTaskHandle(BukkitTask task) implements TaskHandle {

        @Override
        public void cancel() {
            task.cancel();
        }

        @Override
        public boolean isCancelled() {
            return task.isCancelled();
        }
    }
}
