package com.ultikits.zero;

import com.ultikits.zero.bootstrap.internal.ZeroRuntime;
import com.ultikits.zero.game.runtime.Scheduler;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.game.ui.UiService;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The entry point of UltiKits Zero. Construct it with {@link #builder(JavaPlugin)} during {@code
 * onEnable} and close it during {@code onDisable}; there is no static singleton and every plugin
 * owns its own instance.
 *
 * <p>Lifecycle: constructed by the builder, activated by {@link ZeroBuilder#enable()}, closed once
 * by {@link #close()}.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} for accessors;
 * {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for {@link #close()}.
 *
 * @since 0.1.0
 */
public final class Zero {

    private final ZeroRuntime runtime;

    Zero(ZeroRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    /** Starts building a Zero instance for the given plugin. */
    public static ZeroBuilder builder(JavaPlugin plugin) {
        return new ZeroBuilder(Objects.requireNonNull(plugin, "plugin"));
    }

    /** The UI facade owned by this instance. */
    public UiService ui() {
        return runtime.ui();
    }

    /** The scheduler owned by this instance. */
    public Scheduler scheduler() {
        return runtime.scheduler();
    }

    /** The message facade bound to this plugin. */
    public Messages messages() {
        return runtime.messages();
    }

    /** The host plugin. */
    public JavaPlugin plugin() {
        return runtime.plugin();
    }

    /** The plugin-scoped logger used by the library. */
    public Logger logger() {
        return runtime.logger();
    }

    /** Whether the instance is activated and has not been closed. */
    public boolean isRunning() {
        return runtime.isRunning();
    }

    /**
     * Stops the instance: cancels tasks, unregisters listeners, closes components and releases the
     * container. Must run on the server main thread; repeated calls are idempotent.
     */
    public void close() {
        runtime.close();
    }
}
