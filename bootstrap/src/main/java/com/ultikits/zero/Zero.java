package com.ultikits.zero;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.runtime.ReloadReport;
import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.api.ui.UiService;
import com.ultikits.zero.bootstrap.internal.ZeroRuntime;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Repository;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The entry point of UltiKits Zero. Construct it with {@link #builder(JavaPlugin, Platform)} during
 * {@code onEnable} and close it during {@code onDisable}; there is no static singleton and every
 * plugin owns its own instance.
 *
 * <p>The {@link Platform} argument is the only way the composition root learns which server family
 * it runs on. Paper, Folia and the universal distribution each ship a platform implementation; the
 * entry contract itself never references one.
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

    /**
     * Starts building a Zero instance for the given plugin and platform.
     *
     * @param plugin the host plugin
     * @param platform the platform implementation to wire
     * @return a single-use builder
     * @since 0.5.0
     */
    public static ZeroBuilder builder(JavaPlugin plugin, Platform platform) {
        return new ZeroBuilder(
                Objects.requireNonNull(plugin, "plugin"),
                Objects.requireNonNull(platform, "platform"));
    }

    /** The UI facade owned by this instance. */
    public UiService ui() {
        return runtime.ui();
    }

    /** The scheduler owned by this instance. */
    public Scheduler scheduler() {
        return runtime.scheduler();
    }

    /**
     * The bound configuration model for a {@code @ConfigFile} class discovered during activation.
     * Prefer constructor injection inside components; this accessor exists for code that has no
     * component to inject into. It is not a general service locator.
     *
     * @param type the configuration class annotated with {@code @ConfigFile}
     * @param <T> the configuration type
     * @return the bound model
     * @since 0.2.0
     */
    public <T extends ConfigModel> T config(Class<T> type) {
        return runtime.config(type);
    }

    /**
     * The data store owned by this instance. It exposes {@link DataStore#transaction()} and {@link
     * DataStore#flush()} for code that needs more than one repository. Do not close it directly;
     * {@link #close()} owns the lifecycle.
     *
     * @return the data store
     * @since 0.2.0
     */
    public DataStore dataStore() {
        return runtime.dataStore();
    }

    /**
     * The repository for an entity type. The table is opened and loaded on first access; its writes
     * are flushed when this instance closes.
     *
     * @param type the entity class annotated with {@code @Table}
     * @param <T> the entity type
     * @param <ID> the identifier type
     * @return the repository bound to this instance
     */
    public <T extends Entity<ID>, ID> Repository<T, ID> data(Class<T> type) {
        return runtime.data(type);
    }

    /** The message facade bound to this plugin. */
    public Messages messages() {
        return runtime.messages();
    }

    /** The item renderer owned by this instance. */
    public ItemRenderer items() {
        return runtime.itemRenderer();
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
     * Reloads the message catalog and every bound configuration model on the server thread. A
     * failed model keeps its previous snapshot; the report lists every configuration failure and
     * the successful counts. Catalog load failures are logged by the text backend, not reported.
     * Scheduled tasks are not rescheduled and components are not rebuilt.
     *
     * @return the reload report
     * @since 0.4.0
     */
    public ReloadReport reload() {
        return runtime.reload();
    }

    /**
     * Stops the instance: cancels tasks, unregisters listeners, closes components and releases the
     * container. Must run on the server main thread; repeated calls are idempotent.
     */
    public void close() {
        runtime.close();
    }
}
