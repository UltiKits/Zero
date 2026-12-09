package com.ultikits.zero;

import com.ultikits.zero.api.entry.Platform;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Convenience base class that creates and closes a {@link Zero} instance around the plugin
 * lifecycle. Subclasses implement {@link #platform()} and {@link #configure(ZeroBuilder)}; both
 * lifecycle methods are final so the instance cannot be leaked or double-closed.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public abstract class ZeroPlugin extends JavaPlugin {

    private Zero zero;

    /** The platform this plugin runs on; called once during {@code onEnable}. */
    protected abstract Platform platform();

    /** Configures the instance before activation; at least {@code scan(...)} is required. */
    protected abstract void configure(ZeroBuilder builder);

    @Override
    public final void onEnable() {
        ZeroBuilder builder = Zero.builder(this, platform());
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

    /** Called after activation succeeded; the default does nothing. */
    protected void onZeroEnabled(Zero zero) {}

    /** Called before the instance closes; the default does nothing. */
    protected void onZeroDisabled(Zero zero) {}

    /** The running instance; only valid after {@code onEnable} completed. */
    protected final Zero zero() {
        if (zero == null) {
            throw new IllegalStateException("Zero has not been enabled yet");
        }
        return zero;
    }
}
