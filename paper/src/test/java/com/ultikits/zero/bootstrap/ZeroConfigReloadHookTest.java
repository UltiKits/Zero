package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.runtime.ReloadReport;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import com.ultikits.zero.testfixtures.hooked.HookedConfig;
import com.ultikits.zero.testfixtures.hooked.ThrowingConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

/** Covers the {@code ConfigModel.onReload()} hook on the direct and the aggregated reload path. */
class ZeroConfigReloadHookTest {

    private ServerMock server;
    private TestPlugin plugin;
    private Zero zero;

    @BeforeEach
    void setUp() {
        HookedConfig.RELOADS.set(0);
        HookedConfig.BOUND_VALUES.set(0);
        ThrowingConfig.failOnReload = false;
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        TestPlugin.class,
                        new PluginDescriptionFile(
                                "ZeroReloadHook", "1.0.0", TestPlugin.class.getName()));
        zero =
                Zero.builder(plugin, PaperPlatform.create(plugin))
                        .scan("com.ultikits.zero.testfixtures.hooked")
                        .enable();
    }

    @AfterEach
    void tearDown() {
        if (zero != null) {
            zero.close();
        }
        MockBukkit.unmock();
    }

    @Test
    void activationDoesNotRunTheHook() {
        assertThat(zero.config(HookedConfig.class).value()).isEqualTo(1);
        assertThat(HookedConfig.RELOADS).hasValue(0);
    }

    @Test
    void reloadRunsTheHookWithTheNewValuesInstalled() throws IOException {
        Path file = plugin.getDataFolder().toPath().resolve("hooked.yml");
        Files.writeString(file, "value: 7\n", StandardCharsets.UTF_8);

        ReloadReport report = zero.reload();

        assertThat(report.successful()).isTrue();
        assertThat(report.configs()).isEqualTo(2);
        assertThat(HookedConfig.RELOADS).hasValue(1);
        assertThat(HookedConfig.BOUND_VALUES).hasValue(7);
    }

    @Test
    void directReloadRunsTheHookToo() {
        HookedConfig config = zero.config(HookedConfig.class);

        config.reload();

        assertThat(HookedConfig.RELOADS).hasValue(1);
    }

    @Test
    void aFailingHookIsReportedButOtherModelsStillReload() {
        ThrowingConfig.failOnReload = true;

        ReloadReport report = zero.reload();

        assertThat(report.successful()).isFalse();
        assertThat(report.failures()).hasSize(1);
        assertThat(report.failures().get(0).message()).contains("hook failed on purpose");
        assertThat(HookedConfig.RELOADS).hasValue(1);
        assertThat(report.configs()).isEqualTo(1);
    }
}
