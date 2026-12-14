package com.ultikits.zero.platform.folia;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.item.ItemMarker;
import com.ultikits.zero.api.text.Messages;
import com.ultikits.zero.api.ui.spi.UiBackend;
import com.ultikits.zero.bukkit.command.internal.BukkitCommandInstaller;
import com.ultikits.zero.bukkit.config.internal.YamlConfigBinder;
import com.ultikits.zero.bukkit.item.internal.MessagesItemRenderer;
import com.ultikits.zero.bukkit.runtime.internal.BukkitListenerRegistrar;
import com.ultikits.zero.bukkit.text.internal.AdventureTextBackend;
import com.ultikits.zero.bukkit.ui.internal.BukkitUiBackend;
import com.ultikits.zero.platform.folia.runtime.internal.FoliaRuntimeBackend;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

class FoliaPlatformTest {

    private PluginMock plugin;
    private Platform platform;
    private Messages messages;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("ZeroFoliaPlatform");
        platform = FoliaPlatform.create(plugin);
        messages =
                new Messages(
                        "folia-test",
                        new AdventureTextBackend(Logger.getLogger("folia-platform-test")),
                        Locale.US,
                        Path.of("build", "missing-messages"));
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void usesTheFoliaRuntimeAndDelegatesThePaperAdapters() {
        Platform contract = platform;
        assertThat(contract.runtime()).isInstanceOf(FoliaRuntimeBackend.class);
        assertThat(contract.scheduler()).isNotNull();
        assertThat(contract.execution()).isNotNull();
        assertThat(contract.execution()).isSameAs(contract.execution());
        assertThat(contract.text()).isInstanceOf(AdventureTextBackend.class);
        assertThat(contract.config(Map.of())).isInstanceOf(YamlConfigBinder.class);
        assertThat(contract.commands(messages, Map.of(), Map.of(), Map.of()))
                .isInstanceOf(BukkitCommandInstaller.class);
        assertThat(contract.listenerRegistrar()).isInstanceOf(BukkitListenerRegistrar.class);
        assertThat(contract.items(messages, ItemMarker.forPlugin(plugin)))
                .isInstanceOf(MessagesItemRenderer.class);
        assertThat(contract.selection()).isNotNull();
        assertThat(contract.selection().onlinePlayers().count()).isZero();
        UiBackend ui =
                contract.ui(messages, contract.items(messages, ItemMarker.forPlugin(plugin)));
        assertThat(ui).isInstanceOf(BukkitUiBackend.class);
        ui.shutdown();
    }

    @Test
    void opensTheDataStoreAndClosesIt(@org.junit.jupiter.api.io.TempDir Path directory) {
        var store =
                platform.dataStore(
                        directory.resolve("data"), Logger.getLogger("data"), Duration.ofSeconds(5));
        assertThat(store).isNotNull();
        store.close();
        platform.close();
    }

    @Test
    void closeIsIdempotent() {
        platform.close();
        platform.close();
    }
}
