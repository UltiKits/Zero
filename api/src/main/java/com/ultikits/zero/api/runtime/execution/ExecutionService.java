package com.ultikits.zero.api.runtime.execution;

import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;

/**
 * The entry point for context-bound execution: global, asynchronous, region and entity work owned
 * by one {@code Zero} instance.
 *
 * <p>Obtain it from {@code Zero#executors()}, from {@code Platform#execution()} or by constructor
 * injection. The same calls work on Paper and Folia; the platform maps {@code global()}, {@code
 * region(...)} and {@code entity(...)} to its own scheduler. A region or entity executor grants
 * ownership of that chunk or entity only. Global configuration, repositories, signals and
 * cross-region state keep their own thread contracts.
 *
 * <p>There is deliberately no {@code main()} executor: on Paper {@code global()} is the main
 * thread, while Folia has no main thread. Naming a main-thread executor would suggest that region
 * state is safe there, which it is not.
 *
 * <p>Thread affinity: {@code CALLER} for every factory method and for scheduling. An action runs on
 * the context its executor represents. The service is owned by {@code Zero}; {@code Zero.close()}
 * cancels outstanding tasks and later submissions fail with {@code ZERO-5002}. This interface does
 * not expose a {@code close()} method.
 *
 * @since 0.9.0
 */
public interface ExecutionService {

    /**
     * The global context: the server main thread on Paper and the global region tick thread on
     * Folia. It does not own arbitrary entities, chunks or inventories on Folia.
     *
     * @return the global executor
     */
    Executor global();

    /**
     * A worker-pool context. Live server state must not be touched from it.
     *
     * @return the asynchronous executor
     */
    Executor async();

    /**
     * The region that owns the chunk containing the location. The world name and chunk coordinates
     * are copied when this method is called; later mutation of the location does not change the
     * executor. The executor does not follow an entity that moves.
     *
     * @param location the anchor location; its world must not be {@code null}
     * @return the region executor
     * @throws NullPointerException if {@code location} or its world is {@code null}
     */
    Executor region(Location location);

    /**
     * The region that owns the given chunk coordinates. The world name is copied; a world unloaded
     * before submission fails with {@code ZERO-5006}.
     *
     * @param world the world
     * @param chunkX the chunk X coordinate
     * @param chunkZ the chunk Z coordinate
     * @return the region executor
     * @throws NullPointerException if {@code world} is {@code null}
     */
    Executor region(World world, int chunkX, int chunkZ);

    /**
     * The context that owns the entity. The entity scheduler follows teleports and retires on
     * removal; an offline player or removed entity skips the action.
     *
     * @param entity the live entity
     * @return the entity executor
     * @throws NullPointerException if {@code entity} is {@code null}
     */
    Executor entity(Entity entity);

    /**
     * Schedules a value-producing action on the asynchronous context; a convenience for {@code
     * async().submit(supplier)}.
     *
     * @param supplier the value producer
     * @param <T> the result type
     * @return the pending result
     * @throws NullPointerException if {@code supplier} is {@code null}
     */
    default <T> Execution<T> async(Supplier<? extends T> supplier) {
        return async().submit(supplier);
    }

    /**
     * Schedules a value-producing action on the global context; a convenience for {@code
     * global().submit(supplier)}.
     *
     * @param supplier the value producer
     * @param <T> the result type
     * @return the pending result
     * @throws NullPointerException if {@code supplier} is {@code null}
     */
    default <T> Execution<T> global(Supplier<? extends T> supplier) {
        return global().submit(supplier);
    }
}
