package com.ultikits.zero.platform.paper;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.platform.folia.FoliaPlatform;
import org.bukkit.plugin.java.JavaPlugin;

/** The runtime selection behind {@link PaperPlatform#create(JavaPlugin)}. */
final class PaperPlatforms {

    private static final String FOLIA_MARKER = "io.papermc.paper.threadedregions.RegionizedServer";

    private PaperPlatforms() {}

    static Platform create(JavaPlugin plugin) {
        return isFolia() ? FoliaPlatform.create(plugin) : new PaperPlatformImplementation(plugin);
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
