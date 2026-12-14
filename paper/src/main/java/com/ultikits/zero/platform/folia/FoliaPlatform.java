package com.ultikits.zero.platform.folia;

import com.ultikits.zero.api.entry.Platform;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The Folia platform: the Paper adapters with a regionized runtime backend.
 *
 * <p>{@link com.ultikits.zero.platform.paper.PaperPlatform#create(JavaPlugin)} selects this
 * platform automatically on Folia. This factory exists for tests and for plugin authors that want
 * to force the regionized backend regardless of the running server. Everything except scheduling
 * and the global-thread check is delegated to the Paper platform.
 *
 * <p>Audience: platform integrators.
 *
 * <p>Lifecycle: stateless factory; the returned platform is created before activation and closed
 * once by the composition root.
 *
 * <p>Thread affinity: GLOBAL for creation and close; the factory methods are called during
 * activation on the global region thread.
 *
 * <p>API status: experimental
 *
 * @since 0.9.0
 */
public final class FoliaPlatform {

    private FoliaPlatform() {}

    /**
     * Creates a Folia platform for the given plugin.
     *
     * @param plugin the host plugin
     * @return the platform to wire
     */
    public static Platform create(JavaPlugin plugin) {
        return new FoliaPlatformImplementation(plugin);
    }
}
