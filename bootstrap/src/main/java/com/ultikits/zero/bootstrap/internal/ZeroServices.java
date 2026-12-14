package com.ultikits.zero.bootstrap.internal;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.item.ItemMarker;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.selection.SelectionService;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.api.text.LocaleResolver;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.api.ui.UiService;
import com.ultikits.zero.api.ui.spi.UiBackend;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The services of one runtime, created on first use.
 *
 * <p>A plugin that only reads messages never opens the data store or registers a UI listener; a
 * component that injects nothing but {@code Messages} pulls only the text slice. Declarations that
 * inject a service create it during activation through the container's external-bean suppliers.
 *
 * <p>First-creation thread contract: the UI and data store create server-bound state (a listener, a
 * data-directory lock) and must be created on the global thread; {@code messages}, {@code items},
 * {@code selection} and {@code signals} may be created on the calling thread. After {@link
 * #markClosing()} a not-yet-created closeable service fails with {@code ZERO-5002} instead of
 * leaking past {@code close()}.
 */
final class ZeroServices {

    private final JavaPlugin plugin;
    private final Platform platform;
    private final RuntimeBackend backend;
    private final String namespace;
    private final Locale localeFallback;
    private final LocaleResolver localeResolver;
    private final Path catalogDirectory;
    private final Path dataDirectory;
    private final Duration dataFlushTimeout;
    private final ItemRenderer configuredItemRenderer;
    private final Consumer<Throwable> signalFailureHandler;

    private TextBackend textBackend;
    private Messages messages;
    private ItemRenderer itemRenderer;
    private UiBackend uiBackend;
    private UiService uiService;
    private ExecutionService executionService;
    private SelectionService selectionService;
    private DataStore dataStore;
    private SignalScope signalScope;
    private boolean closing;

    ZeroServices(
            JavaPlugin plugin,
            Platform platform,
            RuntimeBackend backend,
            String namespace,
            Locale localeFallback,
            LocaleResolver localeResolver,
            Path catalogDirectory,
            Path dataDirectory,
            Duration dataFlushTimeout,
            ItemRenderer configuredItemRenderer,
            Consumer<Throwable> signalFailureHandler) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.backend = Objects.requireNonNull(backend, "backend");
        this.namespace = Objects.requireNonNull(namespace, "namespace");
        this.localeFallback = Objects.requireNonNull(localeFallback, "localeFallback");
        this.localeResolver = Objects.requireNonNull(localeResolver, "localeResolver");
        this.catalogDirectory = Objects.requireNonNull(catalogDirectory, "catalogDirectory");
        this.dataDirectory = Objects.requireNonNull(dataDirectory, "dataDirectory");
        this.dataFlushTimeout = Objects.requireNonNull(dataFlushTimeout, "dataFlushTimeout");
        this.configuredItemRenderer = configuredItemRenderer;
        this.signalFailureHandler =
                Objects.requireNonNull(signalFailureHandler, "signalFailureHandler");
    }

    synchronized TextBackend textBackend() {
        if (textBackend == null) {
            textBackend = platform.text();
        }
        return textBackend;
    }

    synchronized Messages messages() {
        if (messages == null) {
            messages =
                    new Messages(
                            namespace,
                            textBackend(),
                            localeFallback,
                            localeResolver,
                            catalogDirectory);
            messages.reload();
        }
        return messages;
    }

    synchronized ItemRenderer items() {
        if (itemRenderer == null) {
            itemRenderer =
                    configuredItemRenderer != null
                            ? configuredItemRenderer
                            : platform.items(messages(), ItemMarker.forPlugin(plugin));
        }
        return itemRenderer;
    }

    synchronized UiService ui() {
        if (uiService == null) {
            requireGlobal("UI service");
            requireCreationOpen("UI service");
            uiBackend = platform.ui(messages(), items());
            uiService = new UiService(uiBackend);
        }
        return uiService;
    }

    synchronized ExecutionService execution() {
        if (executionService == null) {
            requireCreationOpen("execution service");
            executionService = platform.execution();
        }
        return executionService;
    }

    synchronized SelectionService selection() {
        if (selectionService == null) {
            selectionService = platform.selection();
        }
        return selectionService;
    }

    synchronized DataStore dataStore() {
        if (dataStore == null) {
            requireGlobal("data store");
            requireCreationOpen("data store");
            dataStore = platform.dataStore(dataDirectory, plugin.getLogger(), dataFlushTimeout);
        }
        return dataStore;
    }

    synchronized SignalScope signals() {
        if (signalScope == null) {
            requireCreationOpen("signal scope");
            signalScope = SignalScope.create(backend::isGlobalThread, signalFailureHandler);
        }
        return signalScope;
    }

    /** Marks the runtime as closing so no new closeable service is created after this point. */
    synchronized void markClosing() {
        closing = true;
    }

    /** Shuts the UI backend down if it was ever created; safe when it was not. */
    synchronized void shutdownUi() {
        UiBackend backendToShutdown = uiBackend;
        uiBackend = null;
        uiService = null;
        if (backendToShutdown != null) {
            backendToShutdown.shutdown();
        }
    }

    /** Disposes the root signal scope if it was ever created. */
    synchronized void closeSignals() {
        SignalScope scope = signalScope;
        signalScope = null;
        if (scope != null) {
            scope.close();
        }
    }

    /** Flushes and closes the data store if it was ever created. */
    synchronized void closeDataStore() {
        DataStore store = dataStore;
        dataStore = null;
        if (store != null) {
            store.close();
        }
    }

    private void requireGlobal(String service) {
        if (!backend.isGlobalThread()) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_OFF_THREAD,
                    "the " + service + " must be initialised on the server main thread");
        }
    }

    private void requireCreationOpen(String service) {
        if (closing) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_CLOSED,
                    "cannot initialise the " + service + " while Zero is closing");
        }
    }
}
