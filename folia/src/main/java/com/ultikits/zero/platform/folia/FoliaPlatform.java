package com.ultikits.zero.platform.folia;

import com.ultikits.zero.api.command.SuggestionProvider;
import com.ultikits.zero.api.command.spi.CommandInstaller;
import com.ultikits.zero.api.config.spi.ConfigBinder;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.item.ItemMarker;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.api.ui.spi.UiBackend;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.config.spi.ConfigConverter;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import com.ultikits.zero.platform.folia.runtime.internal.FoliaRuntimeBackend;
import com.ultikits.zero.platform.paper.PaperPlatform;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.logging.Logger;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The Folia platform: the Paper adapters with a regionized runtime backend. Everything except
 * scheduling and the global-thread check is delegated to {@link PaperPlatform}.
 *
 * <p>Construct one instance on the server thread and pass it to {@link
 * com.ultikits.zero.Zero#builder(JavaPlugin, Platform)}.
 *
 * <p>Audience: plugin authors on Folia and platform integrators.
 *
 * <p>Lifecycle: created before activation; {@link #close()} is called once by the composition root.
 *
 * <p>Thread affinity: GLOBAL for construction and close; the factory methods are called during
 * activation on the global region thread.
 *
 * @since 0.5.0
 */
public final class FoliaPlatform implements Platform {

    private final RuntimeBackend runtime;
    private final PaperPlatform delegate;

    /**
     * Creates a Folia platform for the given plugin.
     *
     * @param plugin the host plugin
     */
    public FoliaPlatform(JavaPlugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        this.runtime = new FoliaRuntimeBackend(plugin);
        this.delegate = new PaperPlatform(plugin, runtime);
    }

    @Override
    public RuntimeBackend runtime() {
        return runtime;
    }

    @Override
    public Scheduler scheduler() {
        return delegate.scheduler();
    }

    @Override
    public TextBackend text() {
        return delegate.text();
    }

    @Override
    public DataStore dataStore(Path directory, Logger logger, Duration flushTimeout) {
        return delegate.dataStore(directory, logger, flushTimeout);
    }

    @Override
    public ConfigBinder config(Map<Class<?>, ConfigConverter<?>> converters) {
        return delegate.config(converters);
    }

    @Override
    public CommandInstaller commands(
            Messages messages,
            Map<Class<?>, ArgumentType<?>> argumentTypes,
            Map<String, SuggestionProvider> suggestions,
            Map<String, IntSupplier> cooldownProviders) {
        return delegate.commands(messages, argumentTypes, suggestions, cooldownProviders);
    }

    @Override
    public ItemRenderer items(Messages messages, ItemMarker marker) {
        return delegate.items(messages, marker);
    }

    @Override
    public UiBackend ui(Messages messages, ItemRenderer itemRenderer) {
        return delegate.ui(messages, itemRenderer);
    }

    @Override
    public Object playerCacheCleanup(Consumer<UUID> purge) {
        return delegate.playerCacheCleanup(purge);
    }

    @Override
    public void close() {
        delegate.close();
    }
}
