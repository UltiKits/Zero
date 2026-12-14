package com.ultikits.zero.bukkit.runtime.execution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.api.runtime.execution.Executor;
import com.ultikits.zero.bukkit.runtime.internal.BukkitRuntimeBackend;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

class BukkitExecutionServiceTest {

    private ServerMock server;
    private PluginMock plugin;
    private BukkitExecutionService service;
    private WorldMock world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("ZeroExecution");
        service = new BukkitExecutionService(plugin, new BukkitRuntimeBackend(plugin));
        world = server.addSimpleWorld("world");
    }

    @AfterEach
    void tearDown() {
        service.close();
        MockBukkit.unmock();
    }

    @Test
    void globalWorkIsQueuedAndRunsOnTheMainThread() {
        AtomicBoolean ran = new AtomicBoolean();
        AtomicReference<Thread> thread = new AtomicReference<>();

        service.global()
                .execute(
                        () -> {
                            thread.set(Thread.currentThread());
                            ran.set(true);
                        });

        assertThat(ran).isFalse();
        server.getScheduler().performTicks(1);
        assertThat(ran).isTrue();
        assertThat(thread.get()).isSameAs(Thread.currentThread());
        assertThat(service.global().isCurrent()).isTrue();
    }

    @Test
    void asyncWorkRunsOffTheMainThread() throws InterruptedException {
        CountDownLatch ran = new CountDownLatch(1);
        AtomicReference<Thread> thread = new AtomicReference<>();

        service.async()
                .execute(
                        () -> {
                            thread.set(Thread.currentThread());
                            ran.countDown();
                        });
        assertThat(awaitCallback(ran)).isTrue();
        assertThat(thread.get()).isNotSameAs(Thread.currentThread());
        assertThat(service.async().isCurrent()).isFalse();
    }

    @Test
    void regionWorkRunsOnTheMainThreadInTheMockServer() {
        Executor region = service.region(new Location(world, 0, 64, 0));
        AtomicBoolean ran = new AtomicBoolean();

        region.execute(() -> ran.set(true));

        assertThat(ran).isFalse();
        server.getScheduler().performTicks(1);
        assertThat(ran).isTrue();
        assertThat(region.isCurrent()).isTrue();
    }

    @Test
    void aRegionWithAnUnloadedWorldFailsWithTheExecutionCode() {
        WorldMock temporary = server.addSimpleWorld("temporary");
        Executor region = service.region(temporary, 0, 0);
        server.removeWorld(temporary);

        assertThatThrownBy(() -> region.execute(() -> {}))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        failure ->
                                assertThat(((ZeroException) failure).code())
                                        .isEqualTo(ErrorCode.EXECUTION_FAILED));
    }

    @Test
    void entityWorkRunsForAnOnlinePlayer() {
        PlayerMock player = server.addPlayer("Alex");
        Executor entity = service.entity(player);
        AtomicBoolean ran = new AtomicBoolean();

        entity.execute(() -> ran.set(true));

        assertThat(ran).isFalse();
        server.getScheduler().performTicks(1);
        assertThat(ran).isTrue();
        assertThat(entity.isCurrent()).isTrue();
    }

    @Test
    void entityWorkIsSkippedAfterTheEntityIsRemoved() {
        Entity zombie = world.spawnEntity(new Location(world, 0, 64, 0), EntityType.ZOMBIE);
        Executor entity = service.entity(zombie);
        AtomicBoolean ran = new AtomicBoolean();
        zombie.remove();

        entity.execute(() -> ran.set(true));
        server.getScheduler().performTicks(1);

        assertThat(ran).isFalse();
    }

    @Test
    void aSubmittedEntityTaskCompletesWhenTheEntityIsRemovedBeforeExecution() {
        Entity zombie = world.spawnEntity(new Location(world, 0, 64, 0), EntityType.ZOMBIE);
        var execution = service.entity(zombie).submit(() -> "value");

        zombie.remove();
        server.getScheduler().performTicks(1);

        assertThat(execution.isDone()).isTrue();
        assertThat(execution.handle().isCancelled()).isTrue();
    }

    @Test
    void anAsyncResultReturnsToThePlayerContext() {
        PlayerMock player = server.addPlayer("Alex");
        AtomicReference<String> received = new AtomicReference<>();

        service.async(() -> "loaded").thenOn(player, received::set);
        server.getScheduler().waitAsyncTasksFinished();
        server.getScheduler().performTicks(1);

        assertThat(received).hasValue("loaded");
    }

    @Test
    void thenRunsOnTheProducingAsyncContext() throws InterruptedException {
        CountDownLatch ran = new CountDownLatch(1);
        AtomicReference<Thread> thread = new AtomicReference<>();

        service.async(() -> "value")
                .then(
                        value -> {
                            thread.set(Thread.currentThread());
                            ran.countDown();
                        });
        assertThat(awaitCallback(ran)).isTrue();
        assertThat(thread.get()).isNotSameAs(Thread.currentThread());
    }

    @Test
    void aFailedSupplierReachesOnError() throws InterruptedException {
        CountDownLatch ran = new CountDownLatch(1);
        AtomicReference<Throwable> cause = new AtomicReference<>();

        service.async(
                        () -> {
                            throw new IllegalStateException("boom");
                        })
                .onError(
                        failure -> {
                            cause.set(failure);
                            ran.countDown();
                        });
        assertThat(awaitCallback(ran)).isTrue();
        assertThat(cause.get()).isInstanceOf(IllegalStateException.class).hasMessage("boom");
    }

    @Test
    void aNullSupplierResultFailsTheExecution() throws InterruptedException {
        CountDownLatch ran = new CountDownLatch(1);
        AtomicReference<Throwable> cause = new AtomicReference<>();

        service.async(() -> null)
                .onError(
                        failure -> {
                            cause.set(failure);
                            ran.countDown();
                        });
        assertThat(awaitCallback(ran)).isTrue();
        assertThat(cause.get()).isInstanceOf(NullPointerException.class);
    }

    @Test
    void closeCancelsQueuedWorkAndRejectsNewSubmissions() {
        AtomicBoolean ran = new AtomicBoolean();
        TaskHandle handle = service.global().execute(() -> ran.set(true));

        service.close();
        server.getScheduler().performTicks(1);

        assertThat(handle.isCancelled()).isTrue();
        assertThat(ran).isFalse();
        assertThatThrownBy(() -> service.global().execute(() -> {}))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        failure ->
                                assertThat(((ZeroException) failure).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
    }

    @Test
    void callbackFailuresAreLoggedWithTheExecutionCode() {
        List<LogRecord> records = new ArrayList<>();
        Handler handler =
                new Handler() {
                    @Override
                    public void publish(LogRecord record) {
                        records.add(record);
                    }

                    @Override
                    public void flush() {}

                    @Override
                    public void close() {}
                };
        plugin.getLogger().addHandler(handler);
        try {
            service.global()
                    .execute(
                            () -> {
                                throw new IllegalStateException("failed");
                            });
            server.getScheduler().performTicks(1);
        } finally {
            plugin.getLogger().removeHandler(handler);
        }

        assertThat(records)
                .anySatisfy(
                        record ->
                                assertThat(record.getMessage())
                                        .contains(ErrorCode.EXECUTION_FAILED.code()));
    }

    private boolean awaitCallback(CountDownLatch latch) throws InterruptedException {
        for (int attempt = 0; attempt < 100 && latch.getCount() > 0; attempt++) {
            server.getScheduler().waitAsyncTasksFinished();
            if (latch.await(20, TimeUnit.MILLISECONDS)) {
                return true;
            }
        }
        return latch.getCount() == 0;
    }
}
