package com.ultikits.zero.kernel.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a typed configuration file relative to the plugin data folder. The class must extend
 * {@link ConfigModel}; each {@link Entry} field is bound from the YAML file, and missing keys are
 * written back with their comments.
 *
 * @since 0.1.0
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ConfigFile {

    /** File path such as {@code config.yml}; relative, no {@code ..} and no absolute path. */
    String value();
}
