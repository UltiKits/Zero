package com.ultikits.zero.api.entry;

/**
 * A plugin-carried factory for the {@link Platform} the composition root wires. It is the
 * progressive-adoption seam: an ordinary {@link org.bukkit.plugin.java.JavaPlugin} that implements
 * this type can call {@code Zero.builder(plugin)} without naming a platform. {@code ZeroPlugin}
 * does not need it, because its {@code platform()} hook returns the platform directly.
 *
 * <p>A plugin that brings its own platform implements this type; the composition root only sees the
 * returned {@link Platform}.
 *
 * <p>Audience: plugin authors adopting Zero incrementally; platform integrators.
 *
 * <p>Lifecycle: the one-argument {@code Zero.builder(plugin)} resolves this factory before
 * activation. The runtime closes the returned platform on shutdown or activation rollback.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * <p>API status: experimental
 *
 * @since 0.6.0
 */
@FunctionalInterface
public interface PlatformFactory {

    /**
     * Creates the platform owned by this plugin.
     *
     * @return the platform to wire; never {@code null}
     */
    Platform create();
}
