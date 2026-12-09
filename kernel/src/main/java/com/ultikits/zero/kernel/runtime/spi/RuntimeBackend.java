package com.ultikits.zero.kernel.runtime.spi;

import java.util.logging.Logger;

/**
 * The platform port for scheduling, listener registration and logging. The only implementation
 * ships in {@code bukkit.runtime} and {@code platform.folia.runtime}; the kernel never imports a
 * server type.
 *
 * <p>Lifecycle: constructed by the composition root before component discovery, used until close.
 *
 * <p>Thread affinity: defined per method below.
 *
 * @since 0.1.0
 */
public interface RuntimeBackend {

    /** The plugin-scoped logger. Safe from any thread. */
    Logger logger();

    /** Whether the calling thread is the server main thread. Safe from any thread. */
    boolean isGlobalThread();

    /**
     * Schedules work. A non-positive {@code periodTicks} means one run. {@code delayTicks} is
     * measured in Minecraft ticks (20 per second).
     *
     * <p>Thread affinity: {@link Affinity#CALLER}; the returned handle is safe to use from any
     * thread.
     */
    TaskHandle schedule(long delayTicks, long periodTicks, boolean async, Runnable action);

    /**
     * Registers a listener object. The platform adapter validates that the object implements the
     * server listener type and reports a diagnostic otherwise.
     *
     * <p>Thread affinity: {@link Affinity#GLOBAL}.
     */
    void registerListener(Object listener);

    /**
     * Unregisters a listener registered by {@link #registerListener(Object)}.
     *
     * <p>Thread affinity: {@link Affinity#GLOBAL}.
     */
    void unregisterListener(Object listener);
}
