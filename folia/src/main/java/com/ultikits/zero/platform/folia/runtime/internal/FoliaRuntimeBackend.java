package com.ultikits.zero.platform.folia.runtime.internal;

import com.ultikits.zero.bukkit.runtime.internal.AbstractBukkitRuntimeBackend;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import io.papermc.paper.threadedregions.scheduler.AsyncScheduler;
import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Folia implementation of the runtime port. Synchronous work runs on the global region scheduler;
 * asynchronous work uses the async scheduler. {@code BukkitScheduler} is never touched because
 * Folia rejects it.
 *
 * <p>The runtime port exposes tick durations only, so async delays and periods are converted at the
 * boundary: one tick is 50 ms.
 *
 * <p>Implementation package. It is public so the Folia platform can construct it; it is not part of
 * the public contract.
 */
public final class FoliaRuntimeBackend extends AbstractBukkitRuntimeBackend {

    /** One Minecraft tick is 50 ms. */
    public static final long MILLIS_PER_TICK = 50L;

    public FoliaRuntimeBackend(JavaPlugin plugin) {
        super(plugin);
    }

    @Override
    public boolean isGlobalThread() {
        return plugin.getServer().isGlobalTickThread();
    }

    @Override
    public TaskHandle schedule(long delayTicks, long periodTicks, boolean async, Runnable action) {
        Objects.requireNonNull(action, "action");
        if (delayTicks < 0 || periodTicks < 0) {
            throw new IllegalArgumentException("Tick delays and periods must not be negative");
        }
        ScheduledTask task =
                async
                        ? scheduleAsync(delayTicks, periodTicks, action)
                        : scheduleGlobal(delayTicks, periodTicks, action);
        return new FoliaTaskHandle(task);
    }

    private ScheduledTask scheduleGlobal(long delayTicks, long periodTicks, Runnable action) {
        GlobalRegionScheduler scheduler = plugin.getServer().getGlobalRegionScheduler();
        if (periodTicks == 0) {
            if (delayTicks == 0) {
                return scheduler.run(plugin, ignored -> action.run());
            }
            return scheduler.runDelayed(plugin, ignored -> action.run(), delayTicks);
        }
        return scheduler.runAtFixedRate(plugin, ignored -> action.run(), delayTicks, periodTicks);
    }

    private ScheduledTask scheduleAsync(long delayTicks, long periodTicks, Runnable action) {
        AsyncScheduler scheduler = plugin.getServer().getAsyncScheduler();
        long delayMillis = delayTicks * MILLIS_PER_TICK;
        if (periodTicks == 0) {
            if (delayMillis == 0) {
                return scheduler.runNow(plugin, ignored -> action.run());
            }
            return scheduler.runDelayed(
                    plugin, ignored -> action.run(), delayMillis, TimeUnit.MILLISECONDS);
        }
        return scheduler.runAtFixedRate(
                plugin,
                ignored -> action.run(),
                delayMillis,
                periodTicks * MILLIS_PER_TICK,
                TimeUnit.MILLISECONDS);
    }

    private record FoliaTaskHandle(ScheduledTask task) implements TaskHandle {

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
