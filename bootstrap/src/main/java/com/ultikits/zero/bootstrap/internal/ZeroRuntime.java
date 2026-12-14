package com.ultikits.zero.bootstrap.internal;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.command.spi.CommandInstaller;
import com.ultikits.zero.api.config.spi.ConfigBinder;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.runtime.ReloadReport;
import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.listener.ZeroListener;
import com.ultikits.zero.api.runtime.listener.internal.TemporaryListeners;
import com.ultikits.zero.api.runtime.selection.SelectionService;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.api.text.LocaleResolver;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.api.ui.UiService;
import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.runtime.Diagnostic;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.internal.ComponentScanner;
import com.ultikits.zero.kernel.runtime.internal.Container;
import com.ultikits.zero.kernel.runtime.internal.PlayerCacheRegistry;
import com.ultikits.zero.kernel.runtime.internal.RegistrationLedger;
import com.ultikits.zero.kernel.runtime.internal.ScheduledTasks;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.event.Event;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The composition root: discovers the declarations, asks the injected {@link Platform} for the
 * adapters, orders activation and reverses it on close. No business logic and no platform
 * implementation reference lives here.
 *
 * <p>Activation itself is progressive: only the declarations the plugin wrote are discovered, and
 * every other service is created by {@link ZeroServices} when a declaration injects it or the
 * plugin calls the matching accessor. A builder with no scan and no declaration creates a runtime
 * with nothing but the container and the scheduler.
 */
public final class ZeroRuntime {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final JavaPlugin plugin;
    private final Platform platform;
    private final ZeroSettings settings;
    private final ZeroServices services;
    private final RuntimeBackend backend;
    private final Scheduler scheduler;
    private final Diagnostics diagnostics = new Diagnostics();
    private final RegistrationLedger ledger = new RegistrationLedger();
    private final ComponentScanner scanner = new ComponentScanner();
    private final Map<Class<?>, ConfigModel> boundConfigs = new ConcurrentHashMap<>();

    private Container container;
    private ScheduledTasks.Schedules schedules;
    private TemporaryListeners temporaryListeners;
    private volatile boolean running;
    private volatile boolean closing;
    private volatile boolean closed;

    public ZeroRuntime(JavaPlugin plugin, Platform platform, ZeroSettings settings) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.backend = platform.runtime();
        this.scheduler = platform.scheduler();
        Path dataFolder = plugin.getDataFolder().toPath();
        this.services =
                new ZeroServices(
                        plugin,
                        platform,
                        backend,
                        namespace(plugin),
                        settings.localeFallback(),
                        localeResolver(settings),
                        dataFolder.resolve(settings.messagesDirectory()),
                        dataFolder.resolve(settings.dataDirectory()),
                        settings.dataFlushTimeout(),
                        settings.itemRenderer(),
                        this::reportSignalFailure);
    }

    public void enable(Zero zero) {
        Objects.requireNonNull(zero, "zero");
        if (running || closed) {
            throw new IllegalStateException("This Zero runtime has already been started or closed");
        }
        long started = System.nanoTime();
        int scanned = 0;
        int components = 0;
        int configs = 0;
        int commands = 0;
        int routes = 0;
        int listeners = 0;
        int scheduled = 0;
        try {
            List<String> classNames =
                    settings.scanPrefixes().isEmpty()
                            ? List.of()
                            : scanner.classNames(pluginLocation(), settings.scanPrefixes());
            scanned = classNames.size();
            ClassLoader classLoader = plugin.getClass().getClassLoader();
            ZeroDeclarations declarations =
                    ZeroDeclarations.resolve(
                            classNames,
                            settings.explicitComponents(),
                            settings.explicitCommands(),
                            settings.explicitConfigs(),
                            scanner,
                            classLoader,
                            diagnostics);
            diagnostics.throwIfAny();
            components = declarations.components().size();
            configs = declarations.configs().size();
            commands = declarations.commands().size();

            container = new Container(declarations.components(), diagnostics);
            // The UI shutdown is a fixed ledger entry: it runs even if the UI never initialises,
            // and it keeps the pre-0.8.0 close ordering when the UI is created lazily later.
            ledger.add("ui", services::shutdownUi);
            registerExternals(zero);
            bindConfigs(declarations.configs());
            container.instantiateComponents();
            registerPlayerCaches();
            routes = installCommands(declarations.commands());
            listeners = registerListeners();
            schedules =
                    ScheduledTasks.register(
                            container.managedInstances(),
                            backend,
                            ledger,
                            plugin.getLogger(),
                            settings.scheduleProviders());
            scheduled = schedules.size();

            running = true;
            long elapsed = (System.nanoTime() - started) / 1_000_000L;
            plugin.getLogger()
                    .info(
                            PREFIX
                                    + "Scanned "
                                    + scanned
                                    + " classes in "
                                    + elapsed
                                    + " ms: "
                                    + components
                                    + " components, "
                                    + configs
                                    + " configs, "
                                    + commands
                                    + " commands ("
                                    + routes
                                    + " routes), "
                                    + listeners
                                    + " listeners, "
                                    + scheduled
                                    + " scheduled tasks.");
        } catch (RuntimeException | Error failure) {
            rollback();
            throw failure;
        }
    }

    public Scheduler scheduler() {
        ensureOpen();
        return scheduler;
    }

    /** The execution service owned by this runtime. */
    public ExecutionService execution() {
        ensureOpen();
        return services.execution();
    }

    public UiService ui() {
        ensureOpen();
        return services.ui();
    }

    /** The selection service owned by this runtime. */
    public SelectionService selection() {
        ensureOpen();
        return services.selection();
    }

    /** The root signal scope owned by this runtime. */
    public SignalScope signals() {
        ensureOpen();
        return services.signals();
    }

    /**
     * The builder for a temporary listener. The registry and its ledger entry are created on first
     * use, so a plugin that never builds one pays nothing. Registration and close both run on the
     * global thread, which is what makes the first-use creation race-free.
     */
    public <E extends Event> ZeroListener.Builder<E> listener(Class<E> eventType) {
        ensureOpen();
        Objects.requireNonNull(eventType, "eventType");
        TemporaryListeners registry;
        synchronized (this) {
            if (temporaryListeners == null) {
                temporaryListeners =
                        TemporaryListeners.create(
                                platform.listenerRegistrar(),
                                scheduler,
                                backend::isGlobalThread,
                                plugin.getLogger());
                ledger.add("temporary listeners", temporaryListeners::close);
            }
            registry = temporaryListeners;
        }
        return registry.builder(eventType);
    }

    /** The item renderer owned by this runtime. */
    public ItemRenderer itemRenderer() {
        ensureOpen();
        return services.items();
    }

    /** The data store owned by this runtime. */
    public DataStore dataStore() {
        ensureOpen();
        return services.dataStore();
    }

    /**
     * The configuration model for a {@code @ConfigFile} class. A discovered model is returned from
     * its bound snapshot; an undiscovered one is bound on demand on the global thread and joins
     * {@link #reload()}.
     */
    public <T extends ConfigModel> T config(Class<T> type) {
        ensureOpen();
        Objects.requireNonNull(type, "type");
        if (!ConfigModel.class.isAssignableFrom(type)
                || !type.isAnnotationPresent(ConfigFile.class)) {
            throw new IllegalArgumentException(
                    type.getName() + " is not a @ConfigFile configuration model");
        }
        ConfigModel bound = boundConfigs.get(type);
        if (bound != null) {
            return type.cast(bound);
        }
        if (!backend.isGlobalThread()) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_OFF_THREAD,
                    "Zero.config("
                            + type.getSimpleName()
                            + ") must bind an undiscovered model on the server main thread");
        }
        if (closing) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_CLOSED,
                    "cannot bind " + type.getName() + " while Zero is closing");
        }
        ConfigModel model = (ConfigModel) container.create(type);
        ConfigBinder binder = platform.config(settings.converters());
        binder.bind(model, type);
        container.registerSingleton(type, model);
        boundConfigs.put(type, model);
        return type.cast(model);
    }

    /** The repository for an entity type, opened lazily. */
    public <T extends Entity<ID>, ID> Repository<T, ID> data(Class<T> type) {
        ensureOpen();
        return dataStore().repository(type);
    }

    public Messages messages() {
        ensureOpen();
        return services.messages();
    }

    public JavaPlugin plugin() {
        return plugin;
    }

    public Logger logger() {
        return plugin.getLogger();
    }

    public boolean isRunning() {
        return running && !closed;
    }

    /**
     * Reloads catalogs, then each bound model, then the key-bound schedules. Model and schedule
     * failures are collected independently. Validation preserves old values on failure, while a
     * failing reload hook leaves the installed values intact. Catalog warnings go to the log.
     */
    public ReloadReport reload() {
        ensureOpen();
        if (!backend.isGlobalThread()) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_OFF_THREAD,
                    "Zero.reload() must be called from the server main thread");
        }
        int messageEntries = services.messages().reload();
        int reloaded = 0;
        List<Diagnostic> failures = new ArrayList<>();
        for (Map.Entry<Class<?>, ConfigModel> entry : boundConfigs.entrySet()) {
            Class<?> configClass = entry.getKey();
            ConfigModel model = entry.getValue();
            try {
                model.reload();
                reloaded++;
            } catch (ZeroException failure) {
                if (failure.diagnostics().isEmpty()) {
                    failures.add(
                            new Diagnostic(
                                    failure.code(), configClass.getName(), failure.getMessage()));
                } else {
                    failures.addAll(failure.diagnostics());
                }
                logReloadFailure(configClass, failure);
            } catch (RuntimeException failure) {
                failures.add(
                        new Diagnostic(
                                ErrorCode.CONFIG_VALIDATION_FAILED,
                                configClass.getName(),
                                failure.getMessage() == null
                                        ? failure.getClass().getSimpleName()
                                        : failure.getMessage()));
                logReloadFailure(configClass, failure);
            }
        }
        // Key-bound scheduled tasks re-read their providers after the configurations are
        // refreshed, so an operator interval applies without a restart. A failing provider keeps
        // the previous schedule and is reported like a configuration failure.
        failures.addAll(schedules.reschedule());
        plugin.getLogger()
                .info(
                        PREFIX
                                + "Reloaded "
                                + reloaded
                                + " configs and "
                                + messageEntries
                                + " catalog entries; "
                                + failures.size()
                                + " failure(s).");
        return new ReloadReport(reloaded, messageEntries, failures);
    }

    private void logReloadFailure(Class<?> configClass, RuntimeException failure) {
        plugin.getLogger()
                .log(
                        Level.WARNING,
                        PREFIX + "ZERO-2102 reload failed for " + configClass.getName(),
                        failure);
    }

    public void close() {
        if (closed || closing) {
            return;
        }
        if (!backend.isGlobalThread()) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_OFF_THREAD,
                    "Zero.close() must be called from the server main thread");
        }
        closing = true;
        running = false;
        services.markClosing();
        try {
            closeEverything();
        } finally {
            closed = true;
            closing = false;
        }
    }

    private void closeEverything() {
        List<RegistrationLedger.Failure> ledgerFailures = ledger.closeAll();
        List<Container.Failure> containerFailures =
                container == null ? List.of() : container.close();
        logFailures(ledgerFailures, containerFailures);
        services.closeSignals();
        closeDataAndScheduler();
    }

    private Path pluginLocation() {
        try {
            // A test harness or another agent may expose the plugin through a generated subclass
            // whose protection domain has no code source; walk to the first class that does,
            // stopping before the server framework itself.
            for (Class<?> type = plugin.getClass();
                    type != null && type != Object.class;
                    type = type.getSuperclass()) {
                String name = type.getName();
                if (name.startsWith("org.bukkit.") || name.startsWith("java.")) {
                    break;
                }
                var source = type.getProtectionDomain().getCodeSource();
                if (source != null && source.getLocation() != null) {
                    return Path.of(source.getLocation().toURI());
                }
            }
            throw new ZeroException(
                    ErrorCode.DECLARATION_FAILED,
                    "Cannot locate the plugin JAR for " + plugin.getName());
        } catch (URISyntaxException failure) {
            throw new ZeroException(
                    ErrorCode.DECLARATION_FAILED,
                    "Cannot locate the plugin JAR for " + plugin.getName(),
                    failure);
        }
    }

    private void bindConfigs(List<Class<?>> configClasses) {
        if (configClasses.isEmpty()) {
            return;
        }
        ConfigBinder binder = platform.config(settings.converters());
        for (Class<?> configClass : configClasses) {
            ConfigModel model = (ConfigModel) container.create(configClass);
            binder.bind(model, configClass);
            container.registerSingleton(configClass, model);
            boundConfigs.put(configClass, model);
        }
    }

    private int installCommands(List<Class<?>> commandClasses) {
        if (commandClasses.isEmpty()) {
            return 0;
        }
        List<Object> commandInstances = new ArrayList<>();
        for (Class<?> commandClass : commandClasses) {
            commandInstances.add(container.create(commandClass));
        }
        CommandInstaller installer =
                platform.commands(
                        services.messages(),
                        settings.argumentTypes(),
                        settings.suggestions(),
                        settings.cooldownProviders());
        int routes = installer.install(commandInstances);
        ledger.add("commands", installer::uninstallAll);
        return routes;
    }

    private void registerExternals(Zero zero) {
        container.registerSingleton(JavaPlugin.class, plugin);
        container.registerSingleton(RuntimeBackend.class, backend);
        container.registerSingleton(Scheduler.class, scheduler);
        container.registerSingleton(Logger.class, plugin.getLogger());
        container.registerSingleton(Zero.class, zero);
        container.registerSupplier(TextBackend.class, services::textBackend);
        container.registerSupplier(Messages.class, services::messages);
        container.registerSupplier(ItemRenderer.class, services::items);
        container.registerSupplier(UiService.class, services::ui);
        container.registerSupplier(ExecutionService.class, services::execution);
        container.registerSupplier(SelectionService.class, services::selection);
        container.registerSupplier(DataStore.class, services::dataStore);
        container.registerSupplier(SignalScope.class, services::signals);
    }

    private int registerListeners() {
        int count = 0;
        for (Object instance : container.managedInstances()) {
            if (instance instanceof Listener listener) {
                backend.registerListener(listener);
                ledger.add(
                        "listener " + instance.getClass().getName(),
                        () -> backend.unregisterListener(listener));
                count++;
            }
        }
        return count;
    }

    private void registerPlayerCaches() {
        PlayerCacheRegistry registry =
                PlayerCacheRegistry.create(container.managedInstances(), diagnostics);
        diagnostics.throwIfAny();
        if (registry.size() == 0) {
            return;
        }
        Object listener =
                platform.playerCacheCleanup(uuid -> registry.purge(uuid, plugin.getLogger()));
        backend.registerListener(listener);
        ledger.add("player caches", () -> backend.unregisterListener(listener));
    }

    private void rollback() {
        running = false;
        services.markClosing();
        try {
            closeEverything();
        } finally {
            closed = true;
        }
    }

    private void reportSignalFailure(Throwable failure) {
        plugin.getLogger()
                .log(
                        Level.WARNING,
                        PREFIX + "signal graph failure: " + failure.getMessage(),
                        failure);
    }

    private void closeDataAndScheduler() {
        try {
            services.closeDataStore();
        } finally {
            platform.close();
        }
    }

    private void logFailures(
            List<RegistrationLedger.Failure> ledgerFailures,
            List<Container.Failure> containerFailures) {
        for (RegistrationLedger.Failure failure : ledgerFailures) {
            plugin.getLogger()
                    .log(
                            Level.WARNING,
                            PREFIX + "ZERO-5002 cleanup failed: " + failure.description(),
                            failure.cause());
        }
        for (Container.Failure failure : containerFailures) {
            plugin.getLogger()
                    .log(
                            Level.WARNING,
                            PREFIX + "ZERO-5002 close failed: " + failure.location(),
                            failure.cause());
        }
    }

    private void ensureOpen() {
        if (closed) {
            throw new ZeroException(ErrorCode.LIFECYCLE_CLOSED, "Zero has been closed");
        }
    }

    private static LocaleResolver localeResolver(ZeroSettings settings) {
        return settings.localeResolver() == null
                ? LocaleResolver.playerLocale(settings.localeFallback())
                : settings.localeResolver();
    }

    private static String namespace(JavaPlugin plugin) {
        String name = plugin.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
        if (name.isEmpty()) {
            throw new ZeroException(
                    ErrorCode.DECLARATION_FAILED,
                    "The plugin name cannot form a message namespace");
        }
        return name;
    }
}
