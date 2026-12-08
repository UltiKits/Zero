package com.ultikits.zero.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * The kernel lane must run without Paper on its classpath. This is the executable form of ARCH-Z15
 * and backs the CI kernel-lane job; Maven's module graph is the primary enforcement.
 */
class KernelLaneTest {

    @Test
    void paperAndMojangClassesAreAbsent() {
        assertThat(canLoad("org.bukkit.Bukkit")).isFalse();
        assertThat(canLoad("io.papermc.paper.plugin.loader.PluginLoader")).isFalse();
        assertThat(canLoad("com.mojang.brigadier.CommandDispatcher")).isFalse();
    }

    @Test
    void runsOnJava25() {
        assertThat(Runtime.version().feature()).isEqualTo(25);
    }

    private static boolean canLoad(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException expected) {
            return false;
        }
    }
}
