package com.ultikits.zero.kernel.text.spi;

import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.Text;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;

/**
 * The text port: catalog loading, locale lookup and MiniMessage rendering. The only implementation
 * ships in {@code platform.paper.text}.
 *
 * <p>Lifecycle: loaded by the composition root during activation and on explicit reload.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#ASYNC} for {@link
 * #load(Path, Locale)}; {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} for {@link
 * #render(Text, List, Locale)}.
 *
 * @since 0.1.0
 */
public interface TextBackend {

    /**
     * Loads or reloads the catalog directory. A missing directory produces a catalog warning and an
     * empty catalog; a malformed file keeps the previously loaded catalog.
     */
    void load(Path catalogDirectory, Locale fallback);

    /** Number of loaded message entries across all locales. */
    int messageCount();

    /**
     * Whether a path is present in the loaded catalog. The default implementation cannot inspect
     * arbitrary backends and reports {@code false}, so callers use their fallback text.
     */
    default boolean hasMessage(String path) {
        return false;
    }

    /**
     * Renders a text value for a locale. Missing keys fall back through the locale chain and then
     * render as the key itself; they never throw.
     */
    Component render(Text text, List<Arg> args, Locale requested);
}
