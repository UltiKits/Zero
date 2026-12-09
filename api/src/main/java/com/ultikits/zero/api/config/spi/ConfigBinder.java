package com.ultikits.zero.api.config.spi;

import com.ultikits.zero.kernel.config.ConfigModel;

/**
 * The platform port that binds a discovered {@code @ConfigFile} model to its file and reloads it.
 *
 * <p>Audience: platform adapter authors.
 *
 * <p>Lifecycle: created during activation; one model is bound before components are instantiated.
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
     * @param model the created configuration model instance
     * @param type the declared configuration class
     */
    void bind(ConfigModel model, Class<?> type);
}
