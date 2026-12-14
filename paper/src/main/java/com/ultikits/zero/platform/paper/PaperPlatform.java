package com.ultikits.zero.platform.paper;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The Paper-family platform: the Bukkit adapters plus Paper's registry-backed dialogs, with the
 * runtime backend chosen for the server the plugin is running on.
 *
 * <p>{@link ZeroPlugin} calls {@link #create(JavaPlugin)} during {@code onEnable}; plugin authors
 * that write the lifecycle themselves call the same factory and pass the result to {@code
 * Zero.builder(plugin, platform)}. The factory probes the server for Folia's global-region class:
 * on Folia it returns the regionized backend, on Paper the standard Bukkit scheduler. Use {@link
 * #create(JavaPlugin, RuntimeBackend)} only when supplying a backend explicitly.
 *
 * <p>Audience: plugin authors on Paper and Folia; platform integrators.
 *
 * <p>Lifecycle: stateless factory; the returned platform is created before activation and closed
 * once by the composition root.
 *
 * <p>Thread affinity: GLOBAL for creation and close; the factory methods are called during
 * activation on the server thread.
 *
 * <p>API status: experimental
 *
 * @since 0.9.0
 */
public final class PaperPlatform {

    private PaperPlatform() {}

    /**
     * Creates the platform for the running server, selecting the Folia runtime backend when Folia's
     * global-region server class is present.
     *
     * @param plugin the host plugin
     * @return the platform to wire
     */
    public static Platform create(JavaPlugin plugin) {
        return PaperPlatforms.create(plugin);
    }

    /**
     * Creates a Paper platform with an explicit runtime backend. Folia passes its regionized
     * backend so the scheduler and every listener registration use it.
     *
     * @param plugin the host plugin
     * @param runtime the scheduling and listener backend
     * @return the platform to wire
     */
    public static Platform create(JavaPlugin plugin, RuntimeBackend runtime) {
        return new PaperPlatformImplementation(plugin, runtime);
    }
}
