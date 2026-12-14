package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.Zero;
import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.api.runtime.ReloadReport;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

/** Covers provider-bound {@code @Scheduled} activation and the reload reschedule path. */
class ZeroSchedulingKeyTest {

    private static final String SCAN = "com.ultikits.zero.testfixtures.steered";

    private ServerMock server;
    private TestPlugin plugin;
    private Zero zero;
    private final AtomicInteger period = new AtomicInteger(20);
    private final AtomicInteger delay = new AtomicInteger(0);
    private final AtomicInteger reads = new AtomicInteger();
    private final AtomicReference<String> failure = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        period.set(20);
        delay.set(0);
        reads.set(0);
        failure.set(null);
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        TestPlugin.class,
                        new PluginDescriptionFile(
                                "ZeroSchedulingKey", "1.0.0", TestPlugin.class.getName()));
    }

    @AfterEach
    void tearDown() {
        if (zero != null) {
            zero.close();
        }
        MockBukkit.unmock();
    }

    @Test
    void providersAreResolvedAtActivation() {
        zero = builder().enable();

        assertThat(zero.isRunning()).isTrue();
        assertThat(reads).hasValueGreaterThanOrEqualTo(1);
    }

    @Test
    void reloadReReadsTheProviders() {
        zero = builder().enable();
        int before = reads.get();

        period.set(60);
        ReloadReport report = zero.reload();

        assertThat(report.successful()).isTrue();
        assertThat(reads).hasValueGreaterThan(before);
        assertThat(report.configs()).isZero();
    }

    @Test
    void aThrowingProviderIsReportedAndThePreviousScheduleIsKept() {
        zero = builder().enable();
        failure.set("provider exploded");

        ReloadReport report = zero.reload();

        assertThat(report.successful()).isFalse();
        assertThat(report.failures()).hasSize(2);
        assertThat(report.failures())
                .allMatch(diagnostic -> diagnostic.message().contains("exploded"));
    }

    @Test
    void anUnknownPeriodKeyFailsActivation() {
        ZeroBuilder builder =
                Zero.builder(plugin, PaperPlatform.create(plugin))
                        .scan(SCAN)
                        .scheduleTicks("steered.delay", zero -> delay.get());

        assertThatThrownBy(builder::enable)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        thrown -> {
                            ZeroException exception = (ZeroException) thrown;
                            assertThat(exception.code())
                                    .isEqualTo(ErrorCode.CONTAINER_INVALID_COMPONENT);
                            assertThat(exception.getMessage()).contains("steered.period");
                        });
    }

    private ZeroBuilder builder() {
        return Zero.builder(plugin, PaperPlatform.create(plugin))
                .scan(SCAN)
                .scheduleTicks(
                        "steered.period",
                        zero -> {
                            reads.incrementAndGet();
                            String message = failure.get();
                            if (message != null) {
                                throw new IllegalStateException(message);
                            }
                            return period.get();
                        })
                .scheduleTicks("steered.delay", zero -> delay.get());
    }
}
