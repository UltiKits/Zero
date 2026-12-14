package com.ultikits.zero.platform.paper;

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
import com.ultikits.zero.bukkit.command.internal.BukkitCommandInstaller;
import com.ultikits.zero.bukkit.config.internal.YamlConfigBinder;
import com.ultikits.zero.bukkit.item.internal.MessagesItemRenderer;
import com.ultikits.zero.bukkit.runtime.execution.internal.BukkitExecutionService;
import com.ultikits.zero.bukkit.runtime.internal.BukkitListenerRegistrar;
import com.ultikits.zero.bukkit.runtime.internal.BukkitRuntimeBackend;
import com.ultikits.zero.bukkit.runtime.internal.PlayerCacheListener;
import com.ultikits.zero.bukkit.runtime.internal.TaskScheduler;
import com.ultikits.zero.bukkit.runtime.selection.internal.BukkitSelectionService;
import com.ultikits.zero.bukkit.text.internal.AdventureTextBackend;
import com.ultikits.zero.bukkit.ui.internal.BukkitUiBackend;
import com.ultikits.zero.data.internal.JsonDataStore;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.config.spi.ConfigConverter;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import com.ultikits.zero.platform.paper.ui.internal.PaperDialogPresenter;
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
 * The Paper {@link Platform} implementation. Package-private: plugin authors use the {@link
 * PaperPlatform} entry or its static factories, and Folia composes this class through {@link
 * PaperPlatform#create(JavaPlugin, RuntimeBackend)}.
 */
final class PaperPlatformImplementation implements Platform {

    private final JavaPlugin plugin;
    private final RuntimeBackend runtime;
    private final TaskScheduler scheduler;
    private final BukkitExecutionService execution;

    PaperPlatformImplementation(JavaPlugin plugin) {
        this(plugin, new BukkitRuntimeBackend(plugin));
    }

    PaperPlatformImplementation(JavaPlugin plugin, RuntimeBackend runtime) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.scheduler = new TaskScheduler(runtime);
        this.execution = new BukkitExecutionService(plugin, runtime);
    }

    @Override
    public RuntimeBackend runtime() {
        return runtime;
    }

    @Override
    public Scheduler scheduler() {
        return scheduler;
    }

    @Override
    public ExecutionService execution() {
        return execution;
    }

    @Override
    public TextBackend text() {
        return new AdventureTextBackend(plugin.getLogger());
    }

    @Override
    public DataStore dataStore(Path directory, Logger logger, Duration flushTimeout) {
        return new JsonDataStore(directory, scheduler, logger, flushTimeout);
    }

    @Override
    public ConfigBinder config(Map<Class<?>, ConfigConverter<?>> converters) {
        return new YamlConfigBinder(plugin, converters);
    }

    @Override
    public CommandInstaller commands(
            Messages messages,
            Map<Class<?>, ArgumentType<?>> argumentTypes,
            Map<String, SuggestionProvider> suggestions,
            Map<String, IntSupplier> cooldownProviders) {
        return new BukkitCommandInstaller(
                plugin, scheduler, messages, argumentTypes, suggestions, cooldownProviders);
    }

    @Override
    public ItemRenderer items(Messages messages, ItemMarker marker) {
        return new MessagesItemRenderer(messages, marker);
    }

    @Override
    public UiBackend ui(Messages messages, ItemRenderer itemRenderer) {
        return new BukkitUiBackend(
                plugin, runtime, scheduler, messages, itemRenderer, new PaperDialogPresenter());
    }

    @Override
    public SelectionService selection() {
        return new BukkitSelectionService(plugin, runtime, execution);
    }

    @Override
    public ListenerRegistrar listenerRegistrar() {
        return new BukkitListenerRegistrar(plugin);
    }

    @Override
    public Object playerCacheCleanup(Consumer<UUID> purge) {
        return new PlayerCacheListener(purge);
    }

    @Override
    public void close() {
        try {
            execution.close();
        } finally {
            scheduler.close();
        }
    }
}
