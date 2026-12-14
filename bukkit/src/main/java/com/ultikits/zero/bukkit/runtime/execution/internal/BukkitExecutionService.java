package com.ultikits.zero.bukkit.runtime.execution.internal;

import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.execution.Executor;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The Paper/Folia execution service. Global and asynchronous work uses {@link RuntimeBackend};
 * region and entity work uses the Paper-provided Folia scheduler API, which Paper shims to the main
 * thread and Folia maps to the owning region thread.
 *
 * <p>Implementation package. It is public so the Paper platform can construct it; it is not part of
 * the public contract.
 */
public final class BukkitExecutionService implements ExecutionService {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final JavaPlugin plugin;
    private final RuntimeBackend runtime;
    private final Server server;
    private final Set<TaskHandle> tasks = ConcurrentHashMap.newKeySet();
    private final Executor global = new ExecutionExecutors.Global(this);
    private final Executor async = new ExecutionExecutors.Async(this);
    private volatile boolean closed;

    /**
     * Creates the service for one plugin.
     *
     * @param plugin the host plugin
     * @param runtime the runtime port used for global and asynchronous scheduling
     */
    public BukkitExecutionService(JavaPlugin plugin, RuntimeBackend runtime) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.server = plugin.getServer();
    }

    @Override
    public Executor global() {
        return global;
    }

    @Override
    public Executor async() {
        return async;
    }

    @Override
    public Executor region(Location location) {
        Objects.requireNonNull(location, "location");
        World world = Objects.requireNonNull(location.getWorld(), "location.world");
        return region(world, location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    @Override
    public Executor region(World world, int chunkX, int chunkZ) {
        Objects.requireNonNull(world, "world");
        ensureOpen();
        return new ExecutionExecutors.Region(this, world.getName(), chunkX, chunkZ);
    }

    @Override
    public Executor entity(Entity entity) {
        Objects.requireNonNull(entity, "entity");
        ensureOpen();
        return new ExecutionExecutors.Entity(this, entity);
    }

    JavaPlugin plugin() {
        return plugin;
    }

    Server server() {
        return server;
    }

    boolean isGlobalThread() {
        return runtime.isGlobalThread();
    }

    void ensureOpen() {
        if (closed) {
            throw new ZeroException(ErrorCode.LIFECYCLE_CLOSED, "the execution service is closed");
        }
    }

    TaskHandle track(TaskHandle handle) {
        tasks.add(handle);
        return handle;
    }

    void untrack(TaskHandle handle) {
        if (handle != null) {
            tasks.remove(handle);
        }
    }

    TaskHandle scheduleOneShot(long delayTicks, boolean async, Runnable action) {
        ensureOpen();
        Objects.requireNonNull(action, "action");
        ExecutionTaskHandles.Mutable handle = new ExecutionTaskHandles.Mutable();
        tasks.add(handle);
        try {
            TaskHandle scheduled =
                    runtime.schedule(
                            delayTicks,
                            0,
                            async,
                            () -> {
                                try {
                                    action.run();
                                } catch (RuntimeException failure) {
                                    report(failure);
                                } finally {
                                    untrack(handle);
                                }
                            });
            handle.attach(scheduled);
            return handle;
        } catch (RuntimeException failure) {
            untrack(handle);
            throw failure;
        }
    }

    void report(Throwable failure) {
        ErrorCode code =
                failure instanceof ZeroException zero ? zero.code() : ErrorCode.EXECUTION_FAILED;
        String message =
                failure.getMessage() == null
                        ? failure.getClass().getSimpleName()
                        : failure.getMessage();
        plugin.getLogger()
                .log(Level.WARNING, PREFIX + code.tag() + " execution failed: " + message, failure);
    }

    /** Cancels every queued execution and rejects new work. Idempotent. */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        for (TaskHandle task : tasks) {
            try {
                task.cancel();
            } catch (RuntimeException ignored) {
                // A retired task may already be gone; close must remain idempotent.
            }
        }
        tasks.clear();
    }
}
