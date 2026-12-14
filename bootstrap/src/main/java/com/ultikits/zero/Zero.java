package com.ultikits.zero;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.entry.PlatformFactory;
import com.ultikits.zero.api.item.spi.ItemRenderer;
import com.ultikits.zero.api.runtime.ReloadReport;
import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.listener.ZeroListener;
import com.ultikits.zero.api.runtime.selection.SelectionService;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.api.ui.UiService;
import com.ultikits.zero.bootstrap.internal.ZeroRuntime;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Repository;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.event.Event;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The entry point of UltiKits Zero. Each plugin owns its own instance. {@code ZeroPlugin} in the
 * Paper platform package wraps this class for automatic startup and shutdown; a plugin that keeps
 * its own lifecycle calls {@link #builder(JavaPlugin, Platform)} in {@code onEnable} and {@link
 * #close()} in {@code onDisable}. {@link #builder(JavaPlugin)} resolves a plugin-carried {@link
 * PlatformFactory}.
 *
 * <p>Choose declarations before {@link ZeroBuilder#enable()}. Register individual types with {@link
 * ZeroBuilder#command(Class)}, {@link ZeroBuilder#component(Class)} or {@link
 * ZeroBuilder#config(Class)}, or add a package with {@link ZeroBuilder#scan(String)}. A manual
 * builder with no declarations skips scanning. The runtime and scheduler are created during
 * startup. Other services initialize when a declaration, injection or accessor needs them.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for
 * construction, enable, reload, close, repository access and the first use that creates the UI,
 * data store or an undeclared configuration model. Other accessors may run on the calling thread.
 * Use each returned service according to its own thread contract.
 *
 * @since 0.1.0
 */
public final class Zero {

    private final ZeroRuntime runtime;

    Zero(ZeroRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    /**
     * Starts building a Zero instance for a plugin that carries its own platform factory.
     *
     * <p>This is the progressive entry for an ordinary {@link JavaPlugin}: the class implements
     * {@link PlatformFactory}, and this overload resolves it. No scan and no declaration is
     * required; the returned builder can add declarations one at a time or hand the whole package
     * to {@link ZeroBuilder#scan(String)}. A plugin that does not implement the factory passes its
     * platform to {@link #builder(JavaPlugin, Platform)} instead.
     *
     * <pre>{@code
     * public final class MyPlugin extends JavaPlugin implements PlatformFactory {
     *     private Zero zero;
     *
     *     @Override
     *     public Platform create() {
     *         return PaperPlatform.create(this);
     *     }
     *
     *     @Override
     *     public void onEnable() {
     *         zero = Zero.builder(this).command(ShopCommand.class).enable();
     *     }
     * }
     * }</pre>
     *
     * @param plugin the host plugin, which must implement {@link PlatformFactory}
     * @return a single-use builder
     * @throws IllegalStateException when the plugin implements no platform factory
     * @since 0.8.0
     */
    public static ZeroBuilder builder(JavaPlugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        return builder(plugin, platformOf(plugin));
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

    /**
     * Resolves the platform a plugin carries through {@link PlatformFactory}. The progressive
     * {@link #builder(JavaPlugin)} entry uses this check.
     */
    static Platform platformOf(JavaPlugin plugin) {
        if (plugin instanceof PlatformFactory factory) {
            return factory.create();
        }
        throw new IllegalStateException(
                plugin.getClass().getName()
                        + " must implement PlatformFactory or supply an explicit platform"
                        + " (Zero.builder(plugin, platform))");
    }

    /**
     * Returns the UI facade. Its first use creates the backend on the global thread. Use the global
     * thread for UI operations.
     */
    public UiService ui() {
        return runtime.ui();
    }

    /** The scheduler owned by this instance. */
    public Scheduler scheduler() {
        return runtime.scheduler();
    }

    /**
     * The execution service owned by this instance: explicit global, asynchronous, region and
     * entity contexts plus non-blocking result chains. The same calls work on Paper and Folia; a
     * region or entity executor grants ownership of that chunk or entity only.
     *
     * <p>Obtaining the service is caller-safe. {@code global()} is the Paper main thread or the
     * Folia global region thread; {@code region(...)} owns a chunk; {@code entity(...)} follows one
     * entity; {@code async()} is a worker pool. There is no {@code main()} executor and no blocking
     * join. {@link #close()} cancels outstanding work.
     *
     * @return the execution service
     * @since 0.9.0
     */
    public ExecutionService executors() {
        return runtime.execution();
    }

    /**
     * The selection service owned by this instance: live player, entity and chunk queries plus
     * UUID-backed handles. Evaluate live selections and resolve handles on the global thread.
     *
     * @return the selection service
     * @since 0.6.0
     */
    public SelectionService selection() {
        return runtime.selection();
    }

    /**
     * The root signal scope owned by this instance: writable state, derived values, effects and
     * asynchronous signals. It is the same scope injected into components. Child scopes are created
     * with {@link SignalScope#fork()} and closed by their owner; the root scope itself is disposed
     * by {@link #close()}.
     *
     * @return the root signal scope
     * @since 0.7.0
     */
    public SignalScope signals() {
        return runtime.signals();
    }

    /**
     * Starts building a temporary listener for one event type. The returned builder is not
     * registered until {@link ZeroListener#register()} runs, and its handler decides whether the
     * listener removes itself after the first handled event.
     *
     * <pre>{@code
     * ZeroListener listener = zero.listener(PlayerInteractEvent.class)
     *         .filter(event -> event.getPlayer().equals(target) && event.getClickedBlock() != null)
     *         .eventHandler(event -> {
     *             event.getPlayer().sendMessage(Component.text("Block selected."));
     *             return true;
     *         })
     *         .build();
     * listener.register();
     * }</pre>
     *
     * <p>Use a component that implements a listener interface for listeners that live as long as
     * the plugin; use this method for the next matching event. The {@code Zero} instance owns every
     * temporary listener: {@link #close()} unregisters the ones that are still registered.
     *
     * <p>Thread affinity: building may run on any thread. Registration requires the server global
     * thread and fails with {@code ZERO-5001} otherwise; use after {@link #close()} fails with
     * {@code ZERO-5002}.
     *
     * @param eventType a concrete Bukkit event class
     * @param <E> the event type
     * @return a builder bound to this instance
     * @throws NullPointerException if {@code eventType} is {@code null}
     * @throws IllegalArgumentException when the class is not a Bukkit event
     * @since 0.9.0
     */
    public <E extends Event> ZeroListener.Builder<E> listener(Class<E> eventType) {
        return runtime.listener(eventType);
    }

    /**
     * Returns the same bound model on each call. To inject a model at startup, declare it with
     * {@link ZeroBuilder#config(Class)} or scan its package before enabling. Otherwise, the first
     * call binds it on the global thread and adds it to subsequent {@link #reload()} calls.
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
     * Returns the shared store for transactions and explicit flushes. First use opens the data
     * directory on the global thread. Leave shutdown to {@link #close()}.
     *
     * @return the data store
     * @since 0.2.0
     */
    public DataStore dataStore() {
        return runtime.dataStore();
    }

    /**
     * Returns the repository for an entity type. Use the global thread for this method and
     * repository operations. First access loads the entire JSON table synchronously.
     *
     * @param type the entity class annotated with {@code @Table}
     * @param <T> the entity type
     * @param <ID> the identifier type
     * @return the repository bound to this instance
     */
    public <T extends Entity<ID>, ID> Repository<T, ID> data(Class<T> type) {
        return runtime.data(type);
    }

    /** Returns the plugin's message facade. First use loads catalogs on the calling thread. */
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
     * Reloads catalogs and bound configuration models on the global thread, then restarts tasks
     * whose delay or period uses a provider key. Other tasks and existing components remain in
     * place.
     *
     * <p>Model failures are independent. Validation failures preserve the previous values. If
     * {@code onReload()} throws, the new values remain installed. A failed timing provider leaves
     * the previous schedule running. Check the server log separately for catalog warnings.
     *
     * @return counts and diagnostics for this reload
     * @since 0.4.0
     */
    public ReloadReport reload() {
        return runtime.reload();
    }

    /**
     * Releases registrations and components, disposes the root signal scope and closes the data
     * store and platform. The built-in JSON store writes all open tables synchronously. Call this
     * on the global thread. Repeated calls have no effect.
     */
    public void close() {
        runtime.close();
    }
}
