package com.ultikits.zero.bukkit.runtime.execution.internal;

import com.ultikits.zero.api.runtime.Ticks;
import com.ultikits.zero.api.runtime.execution.Execution;
import com.ultikits.zero.api.runtime.execution.Executor;
import com.ultikits.zero.api.runtime.execution.internal.ExecutionImpl;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.RegionScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.bukkit.World;

/** The four context-bound executors returned by {@link BukkitExecutionService}. */
final class ExecutionExecutors {

    private ExecutionExecutors() {}

    private abstract static class Abstract implements Executor {

        final BukkitExecutionService service;

        Abstract(BukkitExecutionService service) {
            this.service = Objects.requireNonNull(service, "service");
        }

        /** An execute variant with a retirement callback; only the entity executor uses it. */
        TaskHandle execute(Runnable action, Runnable retired) {
            return execute(action);
        }

        @Override
        public final <T> Execution<T> submit(Supplier<? extends T> supplier) {
            Objects.requireNonNull(supplier, "supplier");
            CompletableFuture<T> future = new CompletableFuture<>();
            TaskHandle upstream =
                    execute(
                            () -> {
                                if (future.isDone()) {
                                    return;
                                }
                                try {
                                    future.complete(
                                            Objects.requireNonNull(
                                                    supplier.get(),
                                                    "the execution supplier returned null"));
                                } catch (Throwable failure) {
                                    service.report(failure);
                                    future.completeExceptionally(failure);
                                }
                            },
                            () -> future.cancel(false));
            if (ExecutionTaskHandles.isNone(upstream) && !future.isDone()) {
                // A retired entity or an unavailable target never runs the supplier.
                future.cancel(false);
            }
            return new ExecutionImpl<>(service, this, upstream, future, service::report);
        }
    }

    static final class Global extends Abstract {

        Global(BukkitExecutionService service) {
            super(service);
        }

        @Override
        public TaskHandle execute(Runnable action) {
            return service.scheduleOneShot(0, false, action);
        }

        @Override
        public TaskHandle executeLater(Ticks delay, Runnable action) {
            Objects.requireNonNull(delay, "delay");
            return service.scheduleOneShot(delay.value(), false, action);
        }

        @Override
        public boolean isCurrent() {
            return service.isGlobalThread();
        }

        @Override
        public String description() {
            return "global";
        }
    }

    static final class Async extends Abstract {

        Async(BukkitExecutionService service) {
            super(service);
        }

        @Override
        public TaskHandle execute(Runnable action) {
            return service.scheduleOneShot(0, true, action);
        }

        @Override
        public TaskHandle executeLater(Ticks delay, Runnable action) {
            Objects.requireNonNull(delay, "delay");
            return service.scheduleOneShot(delay.value(), true, action);
        }

        @Override
        public boolean isCurrent() {
            // A worker pool has no single owned thread.
            return false;
        }

        @Override
        public String description() {
            return "async";
        }
    }

    static final class Region extends Abstract {

        private final String worldName;
        private final int chunkX;
        private final int chunkZ;

        Region(BukkitExecutionService service, String worldName, int chunkX, int chunkZ) {
            super(service);
            this.worldName = Objects.requireNonNull(worldName, "worldName");
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }

        @Override
        public TaskHandle execute(Runnable action) {
            return schedule(0, action);
        }

        @Override
        public TaskHandle executeLater(Ticks delay, Runnable action) {
            Objects.requireNonNull(delay, "delay");
            return schedule(delay.value(), action);
        }

        private TaskHandle schedule(long delayTicks, Runnable action) {
            service.ensureOpen();
            Objects.requireNonNull(action, "action");
            World world = service.server().getWorld(worldName);
            if (world == null) {
                throw new ZeroException(
                        ErrorCode.EXECUTION_FAILED, "World is not loaded: " + worldName);
            }
            AtomicReference<TaskHandle> reference = new AtomicReference<>();
            RegionScheduler scheduler = service.server().getRegionScheduler();
            ScheduledTask task =
                    delayTicks == 0
                            ? scheduler.run(
                                    service.plugin(),
                                    world,
                                    chunkX,
                                    chunkZ,
                                    ignored -> run(action, reference))
                            : scheduler.runDelayed(
                                    service.plugin(),
                                    world,
                                    chunkX,
                                    chunkZ,
                                    ignored -> run(action, reference),
                                    delayTicks);
            TaskHandle handle = ExecutionTaskHandles.of(task);
            reference.set(handle);
            return service.track(handle);
        }

        private void run(Runnable action, AtomicReference<TaskHandle> reference) {
            try {
                action.run();
            } catch (RuntimeException failure) {
                service.report(failure);
            } finally {
                service.untrack(reference.get());
            }
        }

        @Override
        public boolean isCurrent() {
            World world = service.server().getWorld(worldName);
            return world != null && service.server().isOwnedByCurrentRegion(world, chunkX, chunkZ);
        }

        @Override
        public String description() {
            return "region(world=" + worldName + ", chunkX=" + chunkX + ", chunkZ=" + chunkZ + ")";
        }
    }

    static final class Entity extends Abstract {

        private final org.bukkit.entity.Entity entity;

        Entity(BukkitExecutionService service, org.bukkit.entity.Entity entity) {
            super(service);
            this.entity = Objects.requireNonNull(entity, "entity");
        }

        @Override
        TaskHandle execute(Runnable action, Runnable retired) {
            return schedule(0, action, retired);
        }

        @Override
        public TaskHandle execute(Runnable action) {
            return schedule(0, action, null);
        }

        @Override
        public TaskHandle executeLater(Ticks delay, Runnable action) {
            Objects.requireNonNull(delay, "delay");
            return schedule(delay.value(), action, null);
        }

        private TaskHandle schedule(long delayTicks, Runnable action, Runnable retired) {
            service.ensureOpen();
            Objects.requireNonNull(action, "action");
            EntityScheduler scheduler = entity.getScheduler();
            AtomicReference<TaskHandle> reference = new AtomicReference<>();
            ScheduledTask task =
                    delayTicks == 0
                            ? scheduler.run(
                                    service.plugin(), ignored -> run(action, reference), retired)
                            : scheduler.runDelayed(
                                    service.plugin(),
                                    ignored -> run(action, reference),
                                    retired,
                                    delayTicks);
            if (task == null) {
                // The entity is already retired; nothing will run.
                return ExecutionTaskHandles.none();
            }
            TaskHandle handle = ExecutionTaskHandles.of(task);
            reference.set(handle);
            return service.track(handle);
        }

        private void run(Runnable action, AtomicReference<TaskHandle> reference) {
            try {
                action.run();
            } catch (RuntimeException failure) {
                service.report(failure);
            } finally {
                service.untrack(reference.get());
            }
        }

        @Override
        public boolean isCurrent() {
            return entity.isValid() && service.server().isOwnedByCurrentRegion(entity);
        }

        @Override
        public String description() {
            return "entity(" + entity.getUniqueId() + ")";
        }
    }
}
