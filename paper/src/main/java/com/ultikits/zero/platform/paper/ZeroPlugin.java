package com.ultikits.zero.platform.paper;

import com.ultikits.zero.Zero;
import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.api.entry.Platform;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Convenience base class for a Paper-family plugin: it creates and closes a {@link Zero} instance
 * around the plugin lifecycle and declares the platform itself. This is the full-adoption tier:
 * Zero scans the plugin main class package and owns the whole plugin lifecycle. A plugin that wants
 * to adopt Zero incrementally keeps extending {@link JavaPlugin} and uses {@link
 * Zero#builder(JavaPlugin, Platform)} instead.
 *
 * <p>A minimal subclass declares nothing but the superclass:
 *
 * <pre>{@code
 * public final class MyPlugin extends ZeroPlugin {}
 * }</pre>
 *
 * <p>The default {@link #platform()} probes the server for Folia's global-region class and picks
 * the Paper or the Folia runtime backend accordingly, so the same JAR runs on both. Subclasses that
 * bring a custom {@link Platform} override {@link #platform()}.
 *
 * <p>The package of the plugin main class declared in the plugin description is scanned for
 * {@code @Component}, {@code @Service}, {@code @Command} and {@code @ConfigFile} classes. Override
 * {@link #configure(ZeroBuilder)} for additional declarations or settings.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public abstract class ZeroPlugin extends JavaPlugin {

    private Zero zero;

    /**
     * The platform this plugin runs on; called once during {@code onEnable}.
     *
     * <p>The default returns {@link PaperPlatform#create(JavaPlugin)}, which selects the Folia
     * runtime backend when the server is Folia. Override it to supply a custom platform.
     *
     * @return the platform to wire
     */
    protected Platform platform() {
        return PaperPlatform.create(this);
    }

    /**
     * Configures the builder before activation. If the declared main class has a package, its
     * prefix is already on the builder. Scanning starts after this hook returns. Add individual
     * declarations, extra scan prefixes, providers or other settings here.
     *
     * @param builder the builder for this instance
     */
    protected void configure(ZeroBuilder builder) {}

    @Override
    public final void onEnable() {
        ZeroBuilder builder = Zero.builder(this, platform());
        String mainClass = getDescription().getMain();
        int separator = mainClass.lastIndexOf('.');
        if (separator > 0) {
            builder.scan(mainClass.substring(0, separator));
        }
        configure(builder);
        Zero created = builder.enable();
        zero = created;
        try {
            onZeroEnabled(created);
        } catch (RuntimeException | Error failure) {
            zero = null;
            try {
                created.close();
            } catch (RuntimeException | Error closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    @Override
    public final void onDisable() {
        Zero current = zero;
        zero = null;
        if (current == null) {
            return;
        }
        Throwable failure = null;
        try {
            onZeroDisabled(current);
        } catch (RuntimeException | Error callbackFailure) {
            failure = callbackFailure;
        }
        try {
            current.close();
        } catch (RuntimeException | Error closeFailure) {
            if (failure == null) {
                failure = closeFailure;
            } else {
                failure.addSuppressed(closeFailure);
            }
        }
        if (failure instanceof RuntimeException runtimeFailure) {
            throw runtimeFailure;
        }
        if (failure instanceof Error errorFailure) {
            throw errorFailure;
        }
    }

    /**
     * Called after activation, with {@link #zero()} available. If this hook throws, the plugin
     * closes the instance before propagating the failure.
     */
    protected void onZeroEnabled(Zero zero) {}

    /**
     * Called before shutdown. Use the supplied instance because {@link #zero()} has already been
     * cleared. The plugin closes the instance even if this hook throws.
     */
    protected void onZeroDisabled(Zero zero) {}

    /**
     * Returns the active instance from the start of {@link #onZeroEnabled(Zero)} until disable
     * begins.
     *
     * @throws IllegalStateException before activation or once disable begins
     */
    protected final Zero zero() {
        if (zero == null) {
            throw new IllegalStateException("Zero has not been enabled yet");
        }
        return zero;
    }
}
