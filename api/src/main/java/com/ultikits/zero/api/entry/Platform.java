package com.ultikits.zero.api.entry;

import com.ultikits.zero.api.command.SuggestionProvider;
import com.ultikits.zero.api.command.spi.CommandInstaller;
import com.ultikits.zero.api.config.spi.ConfigBinder;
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
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.logging.Logger;

/**
 * Creates the platform adapters used by one {@code Zero} instance. A plugin can implement a {@link
 * PlatformFactory}, override {@code ZeroPlugin.platform()} or pass a platform to {@code
 * Zero.builder(plugin, platform)}.
 *
 * <p>Audience: platform integrators.
 *
 * <p>Lifecycle: the runtime obtains {@link #runtime()} and {@link #scheduler()} during
 * construction. Other adapters are requested when needed by declarations, injection or accessors.
 * The runtime may request a new configuration binder for each model bound on demand. It calls
 * {@link #close()} after closing any open data store.
 *
 * <p>Thread affinity: GLOBAL for construction, activation, configuration binding, opening the data
 * store, UI creation and close. Lazy calls to {@link #text()}, {@link #items(Messages,
 * ItemMarker)}, {@link #selection()} and {@link #execution()} may originate on the calling thread.
 * Each returned adapter has its own thread contract.
 *
 * @since 0.5.0
 */
public interface Platform {

    /** The scheduling, listener-registration and logging port. */
    RuntimeBackend runtime();

    /** The public scheduler facade bound to {@link #runtime()}. */
    Scheduler scheduler();

    /**
     * Creates the execution service: context-bound executors for global, asynchronous, region and
     * entity work. The runtime owns the returned service and closes it before the scheduler.
     *
     * <p>Thread affinity: the call may run on the calling thread; each returned executor has its
     * own contract.
     *
     * @return the execution service owned by this platform
     * @since 0.9.0
     */
    ExecutionService execution();

    /** The catalog loading and text rendering port. */
    TextBackend text();

    /**
     * Opens the data store on the global thread. The runtime owns the returned store. The built-in
     * JSON adapter applies {@code flushTimeout} to flush and transaction commit.
     */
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
     * Creates the selection service: live player, entity and chunk queries plus UUID-backed
     * handles. The returned service performs server reads on the caller's thread and enforces the
     * global-thread contract documented by {@link SelectionService}.
     *
     * @return the selection service owned by this platform
     * @since 0.6.0
     */
    SelectionService selection();

    /**
     * Creates the per-event registration port used by {@code Zero#listener(Class)}. The runtime
     * owns the temporary listeners and removes every remaining registration before it calls {@link
     * #close()}.
     *
     * <p>Thread affinity: called on the calling thread when the first temporary listener is built;
     * the returned port enforces the global thread for registration itself.
     *
     * @return the registration port bound to this platform's plugin
     * @since 0.9.0
     */
    ListenerRegistrar listenerRegistrar();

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
