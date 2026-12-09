package com.ultikits.zero.platform.folia.runtime.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

class FoliaRuntimeBackendTest {

    private ServerMock server;
    private PluginMock plugin;
    private FoliaRuntimeBackend backend;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("ZeroFoliaBackend");
        backend = new FoliaRuntimeBackend(plugin);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void theMainTestThreadIsTheGlobalTickThread() {
        assertThat(backend.isGlobalThread()).isTrue();
        assertThat(backend.logger()).isSameAs(plugin.getLogger());
    }

    @Test
    void schedulesSynchronousWorkOnTheGlobalRegionScheduler() {
        AtomicInteger runs = new AtomicInteger();
        backend.schedule(2, 0, false, runs::incrementAndGet);
        server.getScheduler().performTicks(3);
        assertThat(runs).hasValue(1);
    }

    @Test
    void schedulesRepeatingSynchronousWork() {
        AtomicInteger runs = new AtomicInteger();
        backend.schedule(0, 2, false, runs::incrementAndGet);
        server.getScheduler().performTicks(5);
        assertThat(runs).hasValueGreaterThanOrEqualTo(2);
    }

    @Test
    void schedulesAsynchronousWork() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        backend.schedule(0, 0, true, latch::countDown);
        server.getScheduler().waitAsyncTasksFinished();
        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void rejectsNegativeTicks() {
        assertThatThrownBy(() -> backend.schedule(-1, 0, false, () -> {}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backend.schedule(0, -1, true, () -> {}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void convertsAsyncTicksToMilliseconds() {
        assertThat(FoliaRuntimeBackend.MILLIS_PER_TICK).isEqualTo(50L);
    }
}
