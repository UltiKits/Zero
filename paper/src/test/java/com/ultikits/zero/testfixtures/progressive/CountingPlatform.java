package com.ultikits.zero.testfixtures.progressive;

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
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.logging.Logger;

/**
 * A {@link Platform} decorator that counts every factory call, so a test can prove that an unused
 * slice was never created. Every method delegates to the real Paper platform.
 */
public final class CountingPlatform implements Platform {

    private final Platform delegate;

    public final AtomicInteger text = new AtomicInteger();
    public final AtomicInteger dataStore = new AtomicInteger();
    public final AtomicInteger config = new AtomicInteger();
    public final AtomicInteger commands = new AtomicInteger();
    public final AtomicInteger items = new AtomicInteger();
    public final AtomicInteger ui = new AtomicInteger();
    public final AtomicInteger execution = new AtomicInteger();
    public final AtomicInteger selection = new AtomicInteger();
    public final AtomicInteger listenerRegistrar = new AtomicInteger();
    public final AtomicInteger playerCacheCleanup = new AtomicInteger();
    public final AtomicInteger close = new AtomicInteger();

    public CountingPlatform(Platform delegate) {
        this.delegate = delegate;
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
        execution.incrementAndGet();
        return delegate.execution();
    }

    @Override
    public TextBackend text() {
        text.incrementAndGet();
        return delegate.text();
    }

    @Override
    public DataStore dataStore(Path directory, Logger logger, Duration flushTimeout) {
        dataStore.incrementAndGet();
        return delegate.dataStore(directory, logger, flushTimeout);
    }

    @Override
    public ConfigBinder config(Map<Class<?>, ConfigConverter<?>> converters) {
        config.incrementAndGet();
        return delegate.config(converters);
    }

    @Override
    public CommandInstaller commands(
            Messages messages,
            Map<Class<?>, ArgumentType<?>> argumentTypes,
            Map<String, SuggestionProvider> suggestions,
            Map<String, IntSupplier> cooldownProviders) {
        commands.incrementAndGet();
        return delegate.commands(messages, argumentTypes, suggestions, cooldownProviders);
    }

    @Override
    public ItemRenderer items(Messages messages, ItemMarker marker) {
        items.incrementAndGet();
        return delegate.items(messages, marker);
    }

    @Override
    public UiBackend ui(Messages messages, ItemRenderer itemRenderer) {
        ui.incrementAndGet();
        return delegate.ui(messages, itemRenderer);
    }

    @Override
    public SelectionService selection() {
        selection.incrementAndGet();
        return delegate.selection();
    }

    @Override
    public ListenerRegistrar listenerRegistrar() {
        listenerRegistrar.incrementAndGet();
        return delegate.listenerRegistrar();
    }

    @Override
    public Object playerCacheCleanup(Consumer<UUID> purge) {
        playerCacheCleanup.incrementAndGet();
        return delegate.playerCacheCleanup(purge);
    }

    @Override
    public void close() {
        close.incrementAndGet();
        delegate.close();
    }
}
