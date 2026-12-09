package com.ultikits.zero.platform.universal;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.platform.folia.FoliaPlatform;
import com.ultikits.zero.platform.paper.PaperPlatform;
import java.util.Objects;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Runtime platform selection for the universal artifact: Folia when its global-region server class
 * is present, Paper otherwise.
 *
 * <p>The probe is a class-presence check on the server's own API namespace. It is not a
 * package-name literal of this project, it is not rewritten by shade relocation, and it is the only
 * runtime platform detection the library performs; every other decision is explicit.
 *
 * <p>Audience: plugin authors using {@code com.ultikits:UltiKits-Zero}.
 *
 * <p>Lifecycle: call {@link #create(JavaPlugin)} once per plugin during {@code onEnable} and pass
 * the result to {@link com.ultikits.zero.Zero#builder(JavaPlugin, Platform)}.
 *
 * <p>Thread affinity: GLOBAL.
 *
 * @since 0.5.0
 */
public final class UniversalPlatform {

    private static final String FOLIA_MARKER = "io.papermc.paper.threadedregions.RegionizedServer";

    private UniversalPlatform() {}

    /**
     * Creates the platform matching the running server.
     *
     * @param plugin the host plugin
     * @return a Folia platform on Folia, a Paper platform otherwise
     */
    public static Platform create(JavaPlugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        return isFolia() ? new FoliaPlatform(plugin) : new PaperPlatform(plugin);
    }

    /**
     * Whether the running server exposes Folia's global-region server class.
     *
     * @return {@code true} on Folia
     */
    static boolean isFolia() {
        try {
            Class.forName(FOLIA_MARKER);
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }
}
