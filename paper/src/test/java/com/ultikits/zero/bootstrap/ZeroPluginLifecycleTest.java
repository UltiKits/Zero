package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.platform.paper.ZeroPlugin;
import com.ultikits.zero.testfixtures.autoscan.AutoScanComponent;
import com.ultikits.zero.testfixtures.autoscan.AutoScanPlugin;
import com.ultikits.zero.testfixtures.autoscan.explicit.ExplicitScanPlugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

class ZeroPluginLifecycleTest {

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        FailingEnablePlugin.OBSERVED = null;
        FailingDisablePlugin.OBSERVED = null;
        FailingDisablePlugin.DISABLED = false;
        AutoScanPlugin.OBSERVED = null;
        AutoScanComponent.INITIALISED.set(0);
        AutoScanComponent.DESTROYED.set(0);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void enableCallbackFailureClosesTheInstance() {
        catchThrowable(
                () ->
                        MockBukkit.loadWith(
                                FailingEnablePlugin.class,
                                new PluginDescriptionFile(
                                        "FailingEnable",
                                        "1.0.0",
                                        FailingEnablePlugin.class.getName())));

        assertThat(FailingEnablePlugin.OBSERVED).isNotNull();
        assertThat(FailingEnablePlugin.OBSERVED.isRunning()).isFalse();
    }

    @Test
    void disableCallbackFailureStillClosesTheInstance() {
        FailingDisablePlugin plugin =
                MockBukkit.loadWith(
                        FailingDisablePlugin.class,
                        new PluginDescriptionFile(
                                "FailingDisable", "1.0.0", FailingDisablePlugin.class.getName()));
        Zero zero = FailingDisablePlugin.OBSERVED;
        assertThat(zero.isRunning()).isTrue();

        catchThrowable(() -> server.getPluginManager().disablePlugin(plugin));

        assertThat(FailingDisablePlugin.DISABLED).isTrue();
        assertThat(zero.isRunning()).isFalse();
    }

    @Test
    void entryInterfaceOnlyPluginScansItsOwnPackage() {
        AutoScanPlugin plugin =
                MockBukkit.loadWith(
                        AutoScanPlugin.class,
                        new PluginDescriptionFile(
                                "AutoScan", "1.0.0", AutoScanPlugin.class.getName()));

        assertThat(AutoScanComponent.INITIALISED).hasValue(1);
        assertThat(AutoScanPlugin.OBSERVED).isNotNull();
        assertThat(AutoScanPlugin.OBSERVED.isRunning()).isTrue();

        server.getPluginManager().disablePlugin(plugin);

        assertThat(AutoScanPlugin.OBSERVED.isRunning()).isFalse();
        assertThat(AutoScanComponent.DESTROYED).hasValue(1);
    }

    @Test
    void configureAddsScanPrefixesOnTopOfTheDefault() {
        MockBukkit.loadWith(
                ExplicitScanPlugin.class,
                new PluginDescriptionFile(
                        "ExplicitScan", "1.0.0", ExplicitScanPlugin.class.getName()));

        assertThat(AutoScanComponent.INITIALISED).hasValue(1);
    }

    @Test
    void missingPlatformFactoryFailsWithAClearMessage() {
        Throwable failure =
                catchThrowable(
                        () ->
                                MockBukkit.loadWith(
                                        NoFactoryPlugin.class,
                                        new PluginDescriptionFile(
                                                "NoFactory",
                                                "1.0.0",
                                                NoFactoryPlugin.class.getName())));

        assertThat(failure).isNotNull();
        assertThat(messageChainContains(failure, "PlatformFactory")).isTrue();
    }

    private static boolean messageChainContains(Throwable failure, String text) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (message != null && message.contains(text)) {
                return true;
            }
        }
        return false;
    }

    /** A plugin that declares its platform only through the entry interface. */
    public static class FailingEnablePlugin extends ZeroPlugin {

        static Zero OBSERVED;

        @Override
        protected void onZeroEnabled(Zero zero) {
            OBSERVED = zero;
            throw new IllegalStateException("enable callback failed");
        }
    }

    /** A plugin that overrides {@code platform()} and fails in the disable callback. */
    public static class FailingDisablePlugin extends ZeroPlugin {

        static Zero OBSERVED;
        static volatile boolean DISABLED;

        @Override
        protected Platform platform() {
            return PaperPlatform.create(this);
        }

        @Override
        protected void onZeroEnabled(Zero zero) {
            OBSERVED = zero;
        }

        @Override
        protected void onZeroDisabled(Zero zero) {
            DISABLED = true;
            throw new IllegalStateException("disable callback failed");
        }
    }

    /** A plain JavaPlugin that calls the one-argument builder without a platform factory. */
    public static class NoFactoryPlugin extends JavaPlugin {

        @Override
        public void onEnable() {
            Zero.builder(this);
        }
    }
}
