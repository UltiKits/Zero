package com.ultikits.zero;

import com.ultikits.zero.api.command.SuggestionProvider;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.text.LocaleResolver;
import com.ultikits.zero.bootstrap.internal.ZeroRuntime;
import com.ultikits.zero.bootstrap.internal.ZeroSettings;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.command.annotation.Command;
import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.spi.ConfigConverter;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.Service;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Configures and activates one {@link Zero} instance. A builder is single-use and needs no scan:
 * declare one class with {@link #command(Class)}, {@link #component(Class)} or {@link
 * #config(Class)}, expand to a package with {@link #scan(String)}, optionally change the catalog
 * directory and providers, then call {@link #enable()}. Without declarations, startup still creates
 * the runtime and scheduler. Other services initialize on demand.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} for the
 * declaration methods; {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for {@link
 * #enable()}.
 *
 * @since 0.1.0
 */
public final class ZeroBuilder {

    private static final Pattern PACKAGE_PREFIX =
            Pattern.compile("[a-zA-Z_$][\\w$]*(\\.[a-zA-Z_$][\\w$]*)*");

    private static final Pattern SUGGESTION_KEY = Pattern.compile("[a-z0-9_.-]+");

    private final JavaPlugin plugin;
    private final Platform platform;
    private final List<String> scanPrefixes = new ArrayList<>();
    private final Set<Class<?>> explicitComponents = new LinkedHashSet<>();
    private final Set<Class<?>> explicitCommands = new LinkedHashSet<>();
    private final Set<Class<?>> explicitConfigs = new LinkedHashSet<>();
    private final Map<Class<?>, ArgumentType<?>> argumentTypes = new LinkedHashMap<>();
    private final Map<String, SuggestionProvider> suggestions = new LinkedHashMap<>();
    private final Map<String, IntSupplier> cooldownProviders = new LinkedHashMap<>();
    private final Map<String, ToIntFunction<Zero>> scheduleProviders = new LinkedHashMap<>();
    private final Map<Class<?>, ConfigConverter<?>> converters = new LinkedHashMap<>();
    private String messagesDirectory = "messages";
    private String dataDirectory = "data";
    private Duration dataFlushTimeout = Duration.ofSeconds(5);
    private ItemRenderer itemRenderer;
    private LocaleResolver localeResolver;
    private Locale localeFallback = Locale.US;
    private boolean enabled;

    ZeroBuilder(JavaPlugin plugin, Platform platform) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.platform = Objects.requireNonNull(platform, "platform");
    }

    /**
     * Adds a package prefix for discovery in the plugin JAR at {@link #enable()}. Repeated prefixes
     * are ignored. A manual builder has no default scan. {@code ZeroPlugin} adds the package of the
     * declared main class before calling its configuration hook.
     */
    public ZeroBuilder scan(String packagePrefix) {
        Objects.requireNonNull(packagePrefix, "packagePrefix");
        String prefix = packagePrefix.trim();
        if (!PACKAGE_PREFIX.matcher(prefix).matches()) {
            throw new IllegalArgumentException("Invalid package prefix: " + packagePrefix);
        }
        if (!scanPrefixes.contains(prefix)) {
            scanPrefixes.add(prefix);
        }
        return this;
    }

    /**
     * Declares one command class without scanning the plugin JAR.
     *
     * <p>The class must be annotated with {@code @Command}. It is constructed by the container,
     * injected, and installed exactly like a scanned command. Declaring the same class twice, or
     * combining this call with a scan that already finds it, installs it once. Full declaration
     * validation still happens at activation and is aggregated into the activation failure.
     *
     * @param commandType the command class
     * @return this builder
     * @throws IllegalArgumentException when the class is not annotated with {@code @Command}
     * @since 0.8.0
     */
    public ZeroBuilder command(Class<?> commandType) {
        Objects.requireNonNull(commandType, "commandType");
        if (!commandType.isAnnotationPresent(Command.class)) {
            throw new IllegalArgumentException(
                    commandType.getName() + " is not annotated with @Command");
        }
        explicitCommands.add(commandType);
        return this;
    }

    /**
     * Declares one component class without scanning the plugin JAR.
     *
     * <p>The class must be annotated with {@code @Component} or {@code @Service}. It participates
     * in the same lifecycle as a scanned component: constructor and member injection,
     * {@code @PostConstruct}, {@code @PreDestroy}, listener registration, {@code @Scheduled}
     * methods and {@code @PlayerCache} fields. Declaring the same class twice, or combining this
     * call with a scan that already finds it, creates the component once.
     *
     * @param componentType the component class
     * @return this builder
     * @throws IllegalArgumentException when the class is annotated with neither annotation
     * @since 0.8.0
     */
    public ZeroBuilder component(Class<?> componentType) {
        Objects.requireNonNull(componentType, "componentType");
        if (!componentType.isAnnotationPresent(Component.class)
                && !componentType.isAnnotationPresent(Service.class)) {
            throw new IllegalArgumentException(
                    componentType.getName() + " is not annotated with @Component or @Service");
        }
        explicitComponents.add(componentType);
        return this;
    }

    /**
     * Declares one configuration model without scanning the plugin JAR.
     *
     * <p>The class must be annotated with {@code @ConfigFile}. It is bound during activation, so a
     * component can inject it by constructor. Declaring the same class twice, or combining this
     * call with a scan that already finds it, binds it once.
     *
     * @param configType the configuration class
     * @return this builder
     * @throws IllegalArgumentException when the class is not annotated with {@code @ConfigFile}
     * @since 0.8.0
     */
    public ZeroBuilder config(Class<? extends ConfigModel> configType) {
        Objects.requireNonNull(configType, "configType");
        if (!configType.isAnnotationPresent(ConfigFile.class)) {
            throw new IllegalArgumentException(
                    configType.getName() + " is not annotated with @ConfigFile");
        }
        explicitConfigs.add(configType);
        return this;
    }

    /**
     * Sets the catalog directory relative to the plugin data folder; defaults to {@code messages}.
     */
    public ZeroBuilder messages(String directory) {
        Objects.requireNonNull(directory, "directory");
        Path path;
        try {
            path = Path.of(directory);
        } catch (InvalidPathException exception) {
            throw new IllegalArgumentException(
                    "Invalid catalog directory: " + directory, exception);
        }
        Path normalized = path.normalize();
        if (path.isAbsolute() || normalized.startsWith("..")) {
            throw new IllegalArgumentException(
                    "The catalog directory must stay inside the plugin data folder");
        }
        String value = normalized.toString().replace('\\', '/');
        if (value.isBlank()) {
            throw new IllegalArgumentException("The catalog directory must not be empty");
        }
        this.messagesDirectory = value;
        return this;
    }

    /** Sets the data directory relative to the plugin data folder; defaults to {@code data}. */
    public ZeroBuilder data(String directory) {
        this.dataDirectory = relativeDirectory(directory, "data directory");
        return this;
    }

    /**
     * Overrides the default item renderer. The renderer is injected into components and used by the
     * platform UI backend. The built-in viewer overload resolves catalog keys and uses
     * plugin-scoped metadata. Its no-viewer overload uses the shared default marker.
     */
    public ZeroBuilder itemRenderer(ItemRenderer renderer) {
        this.itemRenderer = Objects.requireNonNull(renderer, "renderer");
        return this;
    }

    /**
     * Sets the maximum wait for the JSON writer during {@code DataStore.flush()} and transaction
     * commit. The default is five seconds. Shutdown writes open tables synchronously without this
     * timeout.
     *
     * @param timeout a positive duration
     * @return this builder
     * @throws IllegalArgumentException if the duration is zero or negative
     */
    public ZeroBuilder dataFlushTimeout(Duration timeout) {
        Objects.requireNonNull(timeout, "timeout");
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("The data flush timeout must be positive");
        }
        this.dataFlushTimeout = timeout;
        return this;
    }

    /**
     * Sets the fallback locale used when the audience has no locale; defaults to {@link Locale#US}.
     */
    public ZeroBuilder localeFallback(Locale locale) {
        this.localeFallback = Objects.requireNonNull(locale, "locale");
        return this;
    }

    /**
     * Replaces the per-recipient locale resolver. The default reads the player's client locale and
     * falls back to {@link #localeFallback(Locale)}; override it to store a language per player.
     *
     * @param resolver the resolver used for every message render
     * @since 0.2.0
     */
    public ZeroBuilder localeResolver(LocaleResolver resolver) {
        this.localeResolver = Objects.requireNonNull(resolver, "resolver");
        return this;
    }

    /**
     * Registers a custom argument parser for a parameter type. A type may be registered once;
     * registering it again is a configuration error instead of silently replacing the parser.
     */
    public <T> ZeroBuilder argument(Class<T> type, ArgumentType<T> parser) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(parser, "parser");
        if (argumentTypes.putIfAbsent(type, parser) != null) {
            throw new IllegalArgumentException("Duplicate argument parser for " + type.getName());
        }
        return this;
    }

    /** Registers a named suggestion provider used by {@code @Arg(suggest = "...")}. */
    public ZeroBuilder suggestion(String key, SuggestionProvider provider) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(provider, "provider");
        if (!SUGGESTION_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid suggestion key: " + key);
        }
        if (suggestions.putIfAbsent(key, provider) != null) {
            throw new IllegalArgumentException("Duplicate suggestion key: " + key);
        }
        return this;
    }

    /**
     * Registers the provider behind a {@code @Cooldown(key = "...")}. Each invocation reaching the
     * cooldown check reads the provider after argument binding and usage-limit checks. A zero or
     * negative result disables the cooldown for that invocation.
     *
     * @param key the provider key, matching the annotation
     * @param seconds the cooldown length in seconds
     * @return this builder
     * @since 0.4.0
     */
    public ZeroBuilder cooldown(String key, IntSupplier seconds) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(seconds, "seconds");
        if (!SUGGESTION_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid cooldown key: " + key);
        }
        if (cooldownProviders.putIfAbsent(key, seconds) != null) {
            throw new IllegalArgumentException("Duplicate cooldown key: " + key);
        }
        return this;
    }

    /**
     * Registers a tick provider for {@code @Scheduled(periodKey = "...")} or
     * {@code @Scheduled(delayKey = "...")}. It receives the owning {@link Zero} during startup,
     * before {@code onZeroEnabled}, so it can read a bound model via {@code zero ->
     * zero.config(MyConfig.class).interval()}.
     *
     * <p>Return a positive period. Negative delays become zero. {@link Zero#reload()} resolves the
     * keys after reloading configurations. A successful resolution restarts the task with a fresh
     * delay. A failed provider keeps the previous schedule and adds a diagnostic. Reloading one
     * configuration directly leaves schedules unchanged.
     *
     * @param key the provider key, matching the annotation
     * @param ticks the period or delay in ticks, given the owning instance
     * @return this builder
     * @since 0.4.0
     */
    public ZeroBuilder scheduleTicks(String key, ToIntFunction<Zero> ticks) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(ticks, "ticks");
        if (!SUGGESTION_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid schedule key: " + key);
        }
        if (scheduleProviders.putIfAbsent(key, ticks) != null) {
            throw new IllegalArgumentException("Duplicate schedule key: " + key);
        }
        return this;
    }

    /**
     * Registers a converter that takes precedence over built-in conversion for this type. The
     * converter applies to a scalar field or to the elements of a {@code List<T>}/{@code Set<T>}
     * field.
     *
     * @param type the field type
     * @param converter the converter
     * @param <T> the field type
     * @return this builder
     * @since 0.4.0
     */
    public <T> ZeroBuilder converter(Class<T> type, ConfigConverter<T> converter) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(converter, "converter");
        if (converters.putIfAbsent(type, converter) != null) {
            throw new IllegalArgumentException(
                    "Duplicate configuration converter for " + type.getName());
        }
        return this;
    }

    private static String relativeDirectory(String directory, String description) {
        Objects.requireNonNull(directory, "directory");
        Path path;
        try {
            path = Path.of(directory);
        } catch (InvalidPathException exception) {
            throw new IllegalArgumentException(
                    "Invalid " + description + ": " + directory, exception);
        }
        Path normalized = path.normalize();
        if (path.isAbsolute() || normalized.startsWith("..")) {
            throw new IllegalArgumentException(
                    "The " + description + " must stay inside the plugin data folder");
        }
        String value = normalized.toString().replace('\\', '/');
        if (value.isBlank()) {
            throw new IllegalArgumentException("The " + description + " must not be empty");
        }
        return value;
    }

    /**
     * Merges explicit declarations with scanned classes, binds declared configurations and starts
     * the components and services they need. Run this on the global thread. Activation failure
     * triggers cleanup of completed registrations and owned resources.
     *
     * @return the running instance
     * @throws IllegalStateException if this builder has already been used
     */
    public Zero enable() {
        if (enabled) {
            throw new IllegalStateException("This ZeroBuilder has already been enabled");
        }
        enabled = true;
        // The provider callbacks receive the instance that owns them; it exists only after the
        // runtime is constructed, and they are first called during enable(), so a holder is enough.
        AtomicReference<Zero> self = new AtomicReference<>();
        Map<String, IntSupplier> scheduleResolvers = new LinkedHashMap<>();
        for (Map.Entry<String, ToIntFunction<Zero>> entry : scheduleProviders.entrySet()) {
            ToIntFunction<Zero> provider = entry.getValue();
            scheduleResolvers.put(
                    entry.getKey(),
                    () -> provider.applyAsInt(Objects.requireNonNull(self.get(), "Zero")));
        }
        ZeroSettings settings =
                new ZeroSettings(
                        List.copyOf(scanPrefixes),
                        List.copyOf(explicitComponents),
                        List.copyOf(explicitCommands),
                        List.copyOf(explicitConfigs),
                        messagesDirectory,
                        dataDirectory,
                        dataFlushTimeout,
                        itemRenderer,
                        localeFallback,
                        localeResolver,
                        Map.copyOf(argumentTypes),
                        Map.copyOf(suggestions),
                        Map.copyOf(cooldownProviders),
                        Map.copyOf(scheduleResolvers),
                        Map.copyOf(converters));
        ZeroRuntime runtime = new ZeroRuntime(plugin, platform, settings);
        Zero zero = new Zero(runtime);
        self.set(zero);
        runtime.enable(zero);
        return zero;
    }
}
