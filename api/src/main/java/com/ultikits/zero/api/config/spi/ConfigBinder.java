package com.ultikits.zero.api.config.spi;

import com.ultikits.zero.kernel.config.ConfigModel;

/**
 * Binds a {@code @ConfigFile} model to its file and installs the reload and save actions.
 *
 * <p>Audience: platform adapter authors.
 *
 * <p>Lifecycle: declared models are bound before component creation. An undeclared model binds on
 * the first {@code Zero.config(type)} call and then joins runtime reloads.
 *
 * <p>Thread affinity: GLOBAL for {@link #bind(ConfigModel, Class)}.
 *
 * @since 0.5.0
 */
public interface ConfigBinder {

    /**
     * Binds the model to the file named by its {@code @ConfigFile} declaration, creating missing
     * keys with their declared comments and leaving unknown keys intact.
     *
     * <p>An implementation must call {@link ConfigModel#completeBinding()} after the fields are
     * populated, so {@link ConfigModel#onBound()} runs exactly once on the initial bind.
     *
     * @param model the created configuration model instance
     * @param type the declared configuration class
     */
    void bind(ConfigModel model, Class<?> type);
}
