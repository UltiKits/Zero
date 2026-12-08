package com.ultikits.zero;

import com.ultikits.zero.bootstrap.internal.ZeroRuntime;
import com.ultikits.zero.game.command.SuggestionProvider;
import com.ultikits.zero.game.item.spi.ItemRenderer;
import com.ultikits.zero.game.text.LocaleResolver;
import com.ultikits.zero.kernel.command.ArgumentType;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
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
    private final List<String> scanPrefixes = new ArrayList<>();
    private final Map<Class<?>, ArgumentType<?>> argumentTypes = new LinkedHashMap<>();
    private final Map<String, SuggestionProvider> suggestions = new LinkedHashMap<>();
    private String messagesDirectory = "messages";
    private String dataDirectory = "data";
    private Duration dataFlushTimeout = Duration.ofSeconds(5);
    private ItemRenderer itemRenderer;
    private LocaleResolver localeResolver;
    private Locale localeFallback = Locale.US;
    private boolean enabled;

    ZeroBuilder(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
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
     * Paper UI backend; the default resolves catalog keys through the plugin's messages.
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
            throw new IllegalStateException("Zero.builder(plugin).scan(packagePrefix) is required");
        }
        enabled = true;
        ZeroRuntime runtime =
                new ZeroRuntime(
                        plugin,
                        List.copyOf(scanPrefixes),
                        messagesDirectory,
                        dataDirectory,
                        dataFlushTimeout,
                        itemRenderer,
                        localeFallback,
                        localeResolver,
                        Map.copyOf(argumentTypes),
                        Map.copyOf(suggestions));
        Zero zero = new Zero(runtime);
        runtime.enable(zero);
        return zero;
    }
}
