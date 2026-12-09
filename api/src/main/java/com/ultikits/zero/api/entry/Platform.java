package com.ultikits.zero.api.entry;

import com.ultikits.zero.api.command.SuggestionProvider;
import com.ultikits.zero.api.command.spi.CommandInstaller;
import com.ultikits.zero.api.config.spi.ConfigBinder;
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
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.logging.Logger;

/**
 * The composition SPI: one per {@code Zero} instance, created by the plugin author and handed to
 * {@link com.ultikits.zero.Zero#builder(org.bukkit.plugin.java.JavaPlugin, Platform)}. It creates
 * every platform port the composition root needs, so {@code bootstrap} never depends on an
 * implementation module.
 *
 * <p>Each factory is called on the server thread during activation, except {@link #runtime()} and
 * {@link #scheduler()}, which are called while the runtime is constructed.
 *
 * <p>Audience: platform integrators. A plugin author constructs one implementation and does not
 * call these methods directly.
 *
 * <p>Lifecycle: created before activation; {@link #close()} is called once by the composition root
 * after the data store is closed. Do not close it yourself.
 *
 * <p>Thread affinity: GLOBAL for construction, factory calls and {@link #close()}.
 *
 * @since 0.5.0
 */
public interface Platform {

    /** The scheduling, listener-registration and logging port. */
    RuntimeBackend runtime();

    /** The public scheduler facade bound to {@link #runtime()}. */
    Scheduler scheduler();

    /** The catalog loading and text rendering port. */
    TextBackend text();

    /** Opens the data store for the given directory; the caller closes the returned store. */
    DataStore dataStore(Path directory, Logger logger, Duration flushTimeout);

    /** Creates the configuration binder for the declared converter table. */
    ConfigBinder config(Map<Class<?>, ConfigConverter<?>> converters);

    /** Creates the command installer for the declared argument, suggestion and policy tables. */
    CommandInstaller commands(
            Messages messages,
            Map<Class<?>, ArgumentType<?>> argumentTypes,
            Map<String, SuggestionProvider> suggestions,
            Map<String, IntSupplier> cooldownProviders);

    /** Creates the default item renderer for the given catalog facade and marker. */
    ItemRenderer items(Messages messages, ItemMarker marker);

    /** Creates the UI backend for the given catalog facade and item renderer. */
    UiBackend ui(Messages messages, ItemRenderer itemRenderer);

    /**
     * Creates the server listener that purges a quitting player's cached entries. The returned
     * object is passed to {@link RuntimeBackend#registerListener(Object)} by the composition root.
     */
    Object playerCacheCleanup(Consumer<UUID> purge);

    /**
     * Releases platform-owned resources (the scheduler and its tasks). The composition root calls
     * this once after the data store has been closed; repeated calls must be idempotent.
     */
    default void close() {}
}
