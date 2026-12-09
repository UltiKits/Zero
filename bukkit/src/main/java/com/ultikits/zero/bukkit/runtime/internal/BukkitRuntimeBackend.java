package com.ultikits.zero.bukkit.runtime.internal;

import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;

/**
 * Bukkit implementation of the runtime port: the standard scheduler, listener registration and
 * logging. Folia uses {@code FoliaRuntimeBackend} instead.
 *
 * <p>Implementation package. It is public so the Paper platform can construct it; it is not part of
 * the public contract.
 */
public final class BukkitRuntimeBackend extends AbstractBukkitRuntimeBackend {

    public BukkitRuntimeBackend(JavaPlugin plugin) {
        super(plugin);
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
