package com.ultikits.zero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.entry.PlatformFactory;
import java.lang.reflect.Proxy;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

/**
 * The entry contract: how {@link Zero} resolves a platform and what the builder refuses. These are
 * the only production classes left in the composition root, so the module keeps its own lane.
 */
class ZeroEntryTest {

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void aPlainPluginNeedsAPlatformFactory() {
        PluginMock plugin = MockBukkit.createMockPlugin("ZeroEntry");

        assertThatThrownBy(() -> Zero.builder(plugin))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PlatformFactory");
    }

    @Test
    void aFactoryPluginSuppliesItsPlatform() {
        FactoryPlugin plugin = MockBukkit.load(FactoryPlugin.class);

        assertThat(Zero.platformOf(plugin)).isSameAs(FactoryPlugin.PLATFORM);
    }

    @Test
    void theBuilderRejectsMissingArguments() {
        PluginMock plugin = MockBukkit.createMockPlugin("ZeroEntry");

        assertThatNullPointerException().isThrownBy(() -> Zero.builder(null, platform()));
        assertThatNullPointerException().isThrownBy(() -> Zero.builder(plugin, null));
    }

    @Test
    void theOneArgumentBuilderAcceptsAFactoryPlugin() {
        FactoryPlugin plugin = MockBukkit.load(FactoryPlugin.class);

        assertThat(Zero.builder(plugin)).isNotNull();
        assertThat(server.isPrimaryThread()).isTrue();
    }

    private static Platform platform() {
        return (Platform)
                Proxy.newProxyInstance(
                        Platform.class.getClassLoader(),
                        new Class<?>[] {Platform.class},
                        (proxy, method, arguments) -> null);
    }

    /** A plugin that carries its own platform factory. */
    public static class FactoryPlugin extends JavaPlugin implements PlatformFactory {

        static final Platform PLATFORM = platform();

        @Override
        public Platform create() {
            return PLATFORM;
        }
    }
}
