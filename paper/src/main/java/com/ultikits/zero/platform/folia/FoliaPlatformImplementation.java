package com.ultikits.zero.platform.folia;

import com.ultikits.zero.api.command.SuggestionProvider;
import com.ultikits.zero.api.command.spi.CommandInstaller;
import com.ultikits.zero.api.config.spi.ConfigBinder;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.item.ItemMarker;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.selection.SelectionService;
import com.ultikits.zero.api.runtime.spi.ListenerRegistrar;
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
 * The Folia {@link Platform} implementation. Package-private: plugin authors use the {@link
 * FoliaPlatform} entry or its static factory; everything except scheduling and the global-thread
 * check is delegated to the Paper platform.
 */
final class FoliaPlatformImplementation implements Platform {

    private final Platform delegate;

    FoliaPlatformImplementation(JavaPlugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        this.delegate = PaperPlatform.create(plugin, new FoliaRuntimeBackend(plugin));
    }

    @Override
    public RuntimeBackend runtime() {
        return delegate.runtime();
    }

    @Override
    public Scheduler scheduler() {
        return delegate.scheduler();
    }

    @Override
    public ExecutionService execution() {
        return delegate.execution();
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
    public SelectionService selection() {
        return delegate.selection();
    }

    @Override
    public ListenerRegistrar listenerRegistrar() {
        return delegate.listenerRegistrar();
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
