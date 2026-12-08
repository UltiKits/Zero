package com.ultikits.zero.kernel.config;

/**
 * Base class for a typed configuration. The binder attaches a reload action after the first bind;
 * {@link #reload()} re-reads the file and replaces the bound values atomically. A validation
 * failure leaves the previous snapshot in place and throws {@link
 * com.ultikits.zero.kernel.runtime.ZeroException}.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for binding and
 * reload; {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} for field reads.
 *
 * @since 0.1.0
 */
public abstract class ConfigModel {

    private Runnable reloader;

    /** Re-reads the backing file; fails before the model is bound. */
    public final void reload() {
        Runnable current = reloader;
        if (current == null) {
            throw new IllegalStateException("This configuration has not been bound yet");
        }
        current.run();
    }
}
