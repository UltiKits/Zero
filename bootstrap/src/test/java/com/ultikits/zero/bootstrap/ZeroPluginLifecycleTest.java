package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.ultikits.zero.Zero;
import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.ZeroPlugin;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.platform.paper.PaperPlatform;
import org.bukkit.plugin.PluginDescriptionFile;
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

    public static class FailingEnablePlugin extends ZeroPlugin {

        static Zero OBSERVED;

        @Override
        protected Platform platform() {
            return new PaperPlatform(this);
        }

        @Override
        protected void configure(ZeroBuilder builder) {
            builder.scan("com.ultikits.zero.bootstrap");
        }

        @Override
        protected void onZeroEnabled(Zero zero) {
            OBSERVED = zero;
            throw new IllegalStateException("enable callback failed");
        }
    }

    public static class FailingDisablePlugin extends ZeroPlugin {

        static Zero OBSERVED;
        static volatile boolean DISABLED;

        @Override
        protected Platform platform() {
            return new PaperPlatform(this);
        }

        @Override
        protected void configure(ZeroBuilder builder) {
            builder.scan("com.ultikits.zero.bootstrap");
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
}
