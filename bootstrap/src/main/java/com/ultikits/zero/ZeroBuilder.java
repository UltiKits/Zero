package com.ultikits.zero;

import com.ultikits.zero.api.command.SuggestionProvider;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.text.LocaleResolver;
import com.ultikits.zero.bootstrap.internal.ZeroRuntime;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.config.spi.ConfigConverter;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Configures and activates one {@link Zero} instance. A builder is single-use: call {@link
 * #scan(String)} at least once, optionally change the catalog directory and fallback locale, then
 * call {@link #enable()}.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for {@link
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
     * Adds a package prefix to scan in the plugin JAR. Only the plugin's own classes are scanned;
     * server and dependency JARs are never scanned. At least one prefix is required.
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
     * platform UI backend; the default resolves catalog keys through the plugin's messages.
     */
    public ZeroBuilder itemRenderer(ItemRenderer renderer) {
        this.itemRenderer = Objects.requireNonNull(renderer, "renderer");
        return this;
    }

    /** Sets how long {@code close()} waits for pending data writes; defaults to five seconds. */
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
     * Registers the provider behind a {@code @Cooldown(key = "...")}. The provider is called on
     * every invocation, so a value read from configuration takes effect after a reload; a result
     * that is zero or negative disables the cooldown for that invocation.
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
     * Registers the provider behind a {@code @Scheduled(periodKey = "...")} or
     * {@code @Scheduled(delayKey = "...")}. The provider returns ticks (20 per second) and is
     * resolved at activation and again by {@code Zero.reload()}, so a value read from configuration
     * applies without a restart.
     *
     * <p>The provider receives the running {@link Zero} instance because it is called while the
     * instance is activating, before {@code onZeroEnabled} has handed it to the plugin: that is
     * what makes {@code zero -> zero.config(MyConfig.class).interval()} work.
     *
     * @param key the provider key, matching the annotation
     * @param ticks the period or delay in ticks, given the running instance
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
     * Registers a converter for a configuration field type that the built-in table does not cover.
     * The converter applies to a scalar field or to the elements of a {@code List<T>}/{@code
     * Set<T>} field.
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
     * Discovers components, activates every slice and returns the running instance. Declaration
     * errors are aggregated into a {@link com.ultikits.zero.kernel.runtime.ZeroException}; on
     * failure all completed steps are rolled back.
     */
    public Zero enable() {
        if (enabled) {
            throw new IllegalStateException("This ZeroBuilder has already been enabled");
        }
        if (scanPrefixes.isEmpty()) {
            throw new IllegalStateException(
                    "Zero.builder(plugin, platform).scan(packagePrefix) is required");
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
        ZeroRuntime runtime =
                new ZeroRuntime(
                        plugin,
                        platform,
                        List.copyOf(scanPrefixes),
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
        Zero zero = new Zero(runtime);
        self.set(zero);
        runtime.enable(zero);
        return zero;
    }
}
