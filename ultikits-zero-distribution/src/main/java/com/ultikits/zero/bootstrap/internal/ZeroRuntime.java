package com.ultikits.zero.bootstrap.internal;

import com.ultikits.zero.Zero;
import com.ultikits.zero.game.command.SuggestionProvider;
import com.ultikits.zero.game.runtime.Scheduler;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.game.ui.UiService;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.internal.ComponentScanner;
import com.ultikits.zero.kernel.runtime.internal.Container;
import com.ultikits.zero.kernel.runtime.internal.RegistrationLedger;
import com.ultikits.zero.kernel.runtime.internal.ScheduledTasks;
import com.ultikits.zero.kernel.runtime.spi.RuntimeBackend;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import com.ultikits.zero.platform.paper.command.internal.PaperCommandInstaller;
import com.ultikits.zero.platform.paper.config.internal.YamlConfigBinder;
import com.ultikits.zero.platform.paper.runtime.internal.PaperRuntimeBackend;
import com.ultikits.zero.platform.paper.runtime.internal.PaperScheduler;
import com.ultikits.zero.platform.paper.text.internal.PaperTextBackend;
import com.ultikits.zero.platform.paper.ui.internal.PaperUiBackend;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The composition root: discovers components, selects the Paper adapters, orders activation and
 * reverses it on close. No business logic lives here.
 */
public final class ZeroRuntime {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final JavaPlugin plugin;
    private final List<String> scanPrefixes;
    private final String messagesDirectory;
    private final Locale localeFallback;
    private final Map<Class<?>, ArgumentType<?>> argumentTypes;
    private final Map<String, SuggestionProvider> suggestions;
    private final RuntimeBackend backend;
    private final Diagnostics diagnostics = new Diagnostics();
    private final RegistrationLedger ledger = new RegistrationLedger();
    private final ComponentScanner scanner = new ComponentScanner();
    private final Scheduler scheduler;

    private Messages messages;
    private UiService uiService;
    private Container container;
    private boolean running;
    private boolean closed;

    public ZeroRuntime(
            JavaPlugin plugin,
            List<String> scanPrefixes,
            String messagesDirectory,
            Locale localeFallback,
            Map<Class<?>, ArgumentType<?>> argumentTypes,
            Map<String, SuggestionProvider> suggestions) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.scanPrefixes = List.copyOf(scanPrefixes);
        this.messagesDirectory = Objects.requireNonNull(messagesDirectory, "messagesDirectory");
        this.localeFallback = Objects.requireNonNull(localeFallback, "localeFallback");
        this.argumentTypes = Map.copyOf(argumentTypes);
        this.suggestions = Map.copyOf(suggestions);
        this.backend = new PaperRuntimeBackend(plugin);
        this.scheduler = new PaperScheduler(backend);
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
            List<String> classNames = scanner.classNames(pluginLocation(), scanPrefixes);
            scanned = classNames.size();
            ClassLoader classLoader = plugin.getClass().getClassLoader();
            List<Class<?>> componentClasses =
                    scanner.loadComponents(classNames, classLoader, diagnostics);
            List<Class<?>> commandClasses =
                    scanner.loadCommands(classNames, classLoader, diagnostics);
            List<Class<?>> configClasses =
                    scanner.loadConfigs(classNames, classLoader, diagnostics);
            diagnostics.throwIfAny();
            for (Class<?> configClass : configClasses) {
                if (componentClasses.contains(configClass)) {
                    diagnostics.add(
                            ErrorCode.CONTAINER_INVALID_COMPONENT,
                            configClass.getName(),
                            "a class cannot be both @Component and @ConfigFile");
                }
            }
            diagnostics.throwIfAny();
            components = componentClasses.size();
            configs = configClasses.size();
            commands = commandClasses.size();

            container = new Container(componentClasses, diagnostics);
            PaperUiBackend uiBackend = new PaperUiBackend(plugin, backend, scheduler);
            uiService = new UiService(uiBackend);
            ledger.add("ui", uiBackend::shutdown);
            PaperTextBackend textBackend = new PaperTextBackend(plugin.getLogger());
            Path catalogDirectory = plugin.getDataFolder().toPath().resolve(messagesDirectory);
            messages = new Messages(namespace(), textBackend, localeFallback, catalogDirectory);
            messages.reload();

            registerExternals(zero, textBackend);
            bindConfigs(configClasses);
            container.instantiateComponents();
            routes = installCommands(commandClasses);
            listeners = registerListeners();
            scheduled =
                    ScheduledTasks.register(
                            container.managedInstances(), backend, ledger, plugin.getLogger());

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

    public UiService ui() {
        ensureOpen();
        return uiService;
    }

    public Messages messages() {
        ensureOpen();
        return Objects.requireNonNull(messages, "messages have not been initialised");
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

    public void close() {
        if (closed) {
            return;
        }
        if (!backend.isGlobalThread()) {
            throw new ZeroException(
                    ErrorCode.LIFECYCLE_OFF_THREAD,
                    "Zero.close() must be called from the server main thread");
        }
        closed = true;
        running = false;
        List<RegistrationLedger.Failure> ledgerFailures = ledger.closeAll();
        List<Container.Failure> containerFailures =
                container == null ? List.of() : container.close();
        logFailures(ledgerFailures, containerFailures);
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
        YamlConfigBinder binder = new YamlConfigBinder(plugin);
        for (Class<?> configClass : configClasses) {
            ConfigModel model = (ConfigModel) container.create(configClass);
            binder.bind(model, configClass);
            container.registerSingleton(configClass, model);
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
        PaperCommandInstaller installer =
                new PaperCommandInstaller(plugin, scheduler, argumentTypes, suggestions);
        int routes = installer.install(commandInstances);
        ledger.add("commands", installer::uninstallAll);
        return routes;
    }

    private void registerExternals(Zero zero, TextBackend textBackend) {
        container.registerSingleton(JavaPlugin.class, plugin);
        container.registerSingleton(RuntimeBackend.class, backend);
        container.registerSingleton(Scheduler.class, scheduler);
        container.registerSingleton(Messages.class, messages);
        container.registerSingleton(UiService.class, uiService);
        container.registerSingleton(TextBackend.class, textBackend);
        container.registerSingleton(Logger.class, plugin.getLogger());
        container.registerSingleton(Zero.class, zero);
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

    private void rollback() {
        running = false;
        List<RegistrationLedger.Failure> ledgerFailures = ledger.closeAll();
        List<Container.Failure> containerFailures =
                container == null ? List.of() : container.close();
        logFailures(ledgerFailures, containerFailures);
        closed = true;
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

    private String namespace() {
        String name = plugin.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
        if (name.isEmpty()) {
            throw new ZeroException(
                    ErrorCode.DECLARATION_FAILED,
                    "The plugin name cannot form a message namespace");
        }
        return name;
    }
}
