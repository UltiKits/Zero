package com.ultikits.zero.api.command.spi;

import java.util.List;

/**
 * The platform port that registers compiled command declarations with the server. The composition
 * root compiles nothing itself: the platform implementation owns the compiler and the command map.
 *
 * <p>Audience: platform adapter authors.
 *
 * <p>Lifecycle: created during activation, installed exactly once, uninstalled once on close.
 *
 * <p>Thread affinity: GLOBAL for {@link #install(List)} and {@link #uninstallAll()}.
 *
 * @since 0.5.0
 */
public interface CommandInstaller {

    /**
     * Compiles and registers every declaration. Declaration errors are aggregated into a {@link
     * com.ultikits.zero.kernel.runtime.ZeroException} before anything is registered; on failure the
     * installer rolls its own registrations back.
     *
     * @param commandInstances instantiated command declarations
     * @return the number of compiled routes
     */
    int install(List<Object> commandInstances);

    /** Removes every command registered by {@link #install(List)}. Idempotent. */
    void uninstallAll();
}
