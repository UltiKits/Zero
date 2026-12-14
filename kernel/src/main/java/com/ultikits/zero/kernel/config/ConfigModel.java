package com.ultikits.zero.kernel.config;

/**
 * Base class for a typed configuration. The binder attaches a reload action and a save action after
 * the first bind; {@link #reload()} re-reads the file and replaces the bound values atomically, and
 * {@link #save()} writes the current field values back to the file.
 *
 * <p>A validation failure during {@link #reload()} leaves the previous snapshot in place; a
 * validation failure during {@link #save()} writes nothing. Both throw {@link
 * com.ultikits.zero.kernel.runtime.ZeroException}.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for binding,
 * reload and save; {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} for field reads.
 *
 * @since 0.1.0
 */
public abstract class ConfigModel {

    private Runnable reloader;
    private Runnable saver;
    private boolean bound;

    /**
     * Re-reads this model on the global thread. Validation failure preserves the old values. {@link
     * #onReload()} runs after the new values are installed. An exception from that hook propagates
     * to the caller and leaves the new values in place. Use {@code Zero.reload()} to refresh all
     * bound models and restart tasks with timing keys.
     *
     * @throws IllegalStateException before the model is bound
     * @since 0.1.0
     */
    public final void reload() {
        Runnable current = reloader;
        if (current == null) {
            throw new IllegalStateException("This configuration has not been bound yet");
        }
        current.run();
        completeBinding();
        onReload();
    }

    /**
     * Called once after initial binding, when fields already hold their file values. Use this hook
     * to initialize signals or other derived state. For a declared model, this runs before
     * component creation and a failure aborts activation. For a model first bound on demand, the
     * failure propagates to the accessor caller.
     *
     * <p>Use {@link #onReload()} for work that must also run on every reload.
     *
     * @since 0.7.0
     */
    protected void onBound() {}

    /**
     * Completes the initial binding. The configuration binder calls this once after populating the
     * fields; plugin code must not call it. A second call is a no-op, so a custom binder that
     * relies on {@link #reload()} instead still gets exactly one {@link #onBound()}.
     *
     * @since 0.7.0
     */
    public final void completeBinding() {
        if (bound) {
            return;
        }
        bound = true;
        onBound();
    }

    /**
     * Called after every successful {@link #reload()}, including a reload triggered by {@code
     * Zero.reload()}. The initial bind calls {@link #onBound()} instead. The new values are already
     * installed, so a listener only has to invalidate or rebuild state derived from them.
     *
     * <p>A throwing hook is reported as a reload failure by {@code Zero.reload()}; the model keeps
     * the new snapshot, because the reload itself already succeeded.
     *
     * @since 0.4.0
     */
    protected void onReload() {}

    /**
     * Writes the current field values back to the backing file. Every field is validated first; a
     * failure changes neither the file nor the bound model. Missing keys are appended with their
     * declared comments, existing values are replaced in place and unknown keys are preserved.
     *
     * @throws IllegalStateException before the model is bound
     * @throws com.ultikits.zero.kernel.runtime.ZeroException when validation or the write fails
     * @since 0.4.0
     */
    public final void save() {
        Runnable current = saver;
        if (current == null) {
            throw new IllegalStateException("This configuration has not been bound yet");
        }
        current.run();
    }
}
