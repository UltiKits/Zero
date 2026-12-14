package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.runtime.ReloadReport;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.demo.CachedComponent;
import com.ultikits.zero.testfixtures.demo.DemoComponent;
import com.ultikits.zero.testfixtures.demo.Point;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class ZeroReloadAndCacheTest {

    private ServerMock server;
    private TestPlugin plugin;
    private Zero zero;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        TestPlugin.class,
                        new PluginDescriptionFile(
                                "ZeroReload", "1.0.0", TestPlugin.class.getName()));
        zero =
                Zero.builder(plugin, PaperPlatform.create(plugin))
                        .scan("com.ultikits.zero.testfixtures.demo")
                        .argument(
                                Point.class,
                                raw -> {
                                    String[] parts = raw.split(",");
                                    return new Point(
                                            Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
                                })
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
    void reloadRefreshesConfigsAndReportsFailures() throws IOException {
        Path configFile = plugin.getDataFolder().toPath().resolve("config.yml");
        Files.writeString(
                configFile,
                "demo:\n  enabled: false\n  max: 7\n  greeting: Hiya\n",
                StandardCharsets.UTF_8);

        ReloadReport report = zero.reload();
        assertThat(report.successful()).isTrue();
        assertThat(report.configs()).isEqualTo(1);
        assertThat(report.failures()).isEmpty();
        assertThat(DemoComponent.CONFIG.max()).isEqualTo(7);

        Files.writeString(
                configFile,
                "demo:\n  enabled: false\n  max: 99\n  greeting: Hiya\n",
                StandardCharsets.UTF_8);
        ReloadReport failed = zero.reload();
        assertThat(failed.successful()).isFalse();
        assertThat(failed.failures()).hasSize(1);
        assertThat(failed.failures().get(0).code()).isEqualTo(ErrorCode.CONFIG_VALIDATION_FAILED);
        assertThat(DemoComponent.CONFIG.max()).isEqualTo(7);
    }

    @Test
    void reloadReportsAReadFailure() throws IOException {
        Path configFile = plugin.getDataFolder().toPath().resolve("config.yml");
        Files.delete(configFile);
        Files.createDirectory(configFile);

        ReloadReport report = zero.reload();
        assertThat(report.successful()).isFalse();
        assertThat(report.failures()).hasSize(1);
        assertThat(report.failures().get(0).code()).isEqualTo(ErrorCode.CONFIG_VALIDATION_FAILED);
    }

    @Test
    void reloadMustRunOnTheServerThread() throws InterruptedException {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread =
                new Thread(
                        () -> {
                            try {
                                zero.reload();
                            } catch (Throwable throwable) {
                                failure.set(throwable);
                            }
                        });
        thread.start();
        thread.join();

        assertThat(failure.get())
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        throwable ->
                                assertThat(((ZeroException) throwable).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_OFF_THREAD));
    }

    @Test
    void reloadAfterCloseIsRejected() {
        zero.close();
        assertThatThrownBy(zero::reload)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        throwable ->
                                assertThat(((ZeroException) throwable).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
    }

    @Test
    void playerCachesArePurgedWhenThePlayerQuits() {
        PlayerMock player = server.addPlayer("Ada");
        UUID id = player.getUniqueId();
        CachedComponent.SESSIONS.put(id, "session");
        CachedComponent.SEEN.add(id);
        CachedComponent.OWNERS.put("ada", id);

        player.disconnect();

        assertThat(CachedComponent.SESSIONS).doesNotContainKey(id);
        assertThat(CachedComponent.SEEN).doesNotContain(id);
        assertThat(CachedComponent.OWNERS).doesNotContainValue(id);
    }
}
