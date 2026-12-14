package com.ultikits.zero.api.runtime.execution.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.api.runtime.Ticks;
import com.ultikits.zero.api.runtime.execution.Execution;
import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.execution.Executor;
import com.ultikits.zero.api.runtime.selection.Handle;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.junit.jupiter.api.Test;

class ExecutionImplTest {

    private final FakeService service = new FakeService();
    private final List<Throwable> failures = new ArrayList<>();

    @Test
    void thenRunsOnTheProducingContext() {
        RecordingExecutor origin = new RecordingExecutor("origin");
        CompletableFuture<String> future = new CompletableFuture<>();
        Execution<String> execution = execution(origin, future);
        List<String> values = new ArrayList<>();

        execution.then(values::add);
        future.complete("value");

        assertThat(values).isEmpty();
        origin.runAll();
        assertThat(values).containsExactly("value");
        assertThat(execution.isDone()).isTrue();
    }

    @Test
    void thenOnRunsOnTheTargetContext() {
        RecordingExecutor origin = new RecordingExecutor("origin");
        RecordingExecutor target = new RecordingExecutor("target");
        CompletableFuture<String> future = new CompletableFuture<>();
        Execution<String> execution = execution(origin, future);
        List<String> values = new ArrayList<>();

        execution.thenOn(target, values::add);
        future.complete("value");

        assertThat(values).isEmpty();
        origin.runAll();
        assertThat(values).isEmpty();
        target.runAll();
        assertThat(values).containsExactly("value");
    }

    @Test
    void onErrorReceivesTheOriginalCauseOnTheProducingContext() {
        RecordingExecutor origin = new RecordingExecutor("origin");
        CompletableFuture<String> future = new CompletableFuture<>();
        Execution<String> execution = execution(origin, future);
        List<Throwable> causes = new ArrayList<>();
        List<String> values = new ArrayList<>();

        execution.then(values::add).onError(causes::add);
        future.completeExceptionally(new IllegalStateException("boom"));
        origin.runAll();

        assertThat(values).isEmpty();
        assertThat(causes).hasSize(1);
        assertThat(causes.getFirst()).isInstanceOf(IllegalStateException.class).hasMessage("boom");
    }

    @Test
    void thenOnHandleHopsThroughTheGlobalContext() {
        RecordingExecutor origin = new RecordingExecutor("origin");
        CompletableFuture<String> future = new CompletableFuture<>();
        Execution<String> execution = execution(origin, future);
        FakeHandle handle = new FakeHandle();
        List<String> values = new ArrayList<>();

        execution.thenOn(handle, values::add);
        future.complete("value");

        assertThat(service.global.queued()).hasSize(1);
        service.global.runAll();
        assertThat(handle.executed).isTrue();
        assertThat(values).containsExactly("value");
    }

    @Test
    void thenOnAbsentHandleIsSkipped() {
        RecordingExecutor origin = new RecordingExecutor("origin");
        CompletableFuture<String> future = new CompletableFuture<>();
        Execution<String> execution = execution(origin, future);
        FakeHandle handle = new FakeHandle();
        handle.absent = true;
        List<String> values = new ArrayList<>();

        execution.thenOn(handle, values::add);
        future.complete("value");
        service.global.runAll();

        assertThat(values).isEmpty();
        assertThat(failures).isEmpty();
    }

    @Test
    void cancellingTheHandleCancelsUpstreamAndSuppressesSuccessCallbacks() {
        RecordingExecutor origin = new RecordingExecutor("origin");
        CompletableFuture<String> future = new CompletableFuture<>();
        SimpleHandle upstream = new SimpleHandle();
        ExecutionImpl<String> execution =
                new ExecutionImpl<>(service, origin, upstream, future, failures::add);
        List<String> values = new ArrayList<>();

        execution.then(values::add);
        execution.handle().cancel();
        future.complete("late");
        origin.runAll();

        assertThat(upstream.cancelled).isTrue();
        assertThat(execution.isDone()).isTrue();
        assertThat(values).isEmpty();
    }

    @Test
    void callbacksRegisteredAfterCompletionStillQueue() {
        RecordingExecutor origin = new RecordingExecutor("origin");
        CompletableFuture<String> future = new CompletableFuture<>();
        future.complete("value");
        Execution<String> execution = execution(origin, future);
        List<String> values = new ArrayList<>();

        execution.then(values::add);

        assertThat(values).isEmpty();
        origin.runAll();
        assertThat(values).containsExactly("value");
    }

    private Execution<String> execution(
            RecordingExecutor origin, CompletableFuture<String> future) {
        return new ExecutionImpl<>(service, origin, new SimpleHandle(), future, failures::add);
    }

    private static final class RecordingExecutor implements Executor {

        private final String name;
        private final List<Runnable> actions = new ArrayList<>();

        private RecordingExecutor(String name) {
            this.name = name;
        }

        @Override
        public TaskHandle execute(Runnable action) {
            actions.add(action);
            return new SimpleHandle();
        }

        @Override
        public TaskHandle executeLater(Ticks delay, Runnable action) {
            return execute(action);
        }

        @Override
        public <T> Execution<T> submit(Supplier<? extends T> supplier) {
            throw new UnsupportedOperationException("not used by this test");
        }

        @Override
        public boolean isCurrent() {
            return false;
        }

        @Override
        public String description() {
            return name;
        }

        private List<Runnable> queued() {
            return actions;
        }

        private void runAll() {
            List<Runnable> current = new ArrayList<>(actions);
            actions.clear();
            current.forEach(Runnable::run);
        }
    }

    private static final class FakeService implements ExecutionService {

        private final RecordingExecutor global = new RecordingExecutor("global");
        private final RecordingExecutor async = new RecordingExecutor("async");

        @Override
        public Executor global() {
            return global;
        }

        @Override
        public Executor async() {
            return async;
        }

        @Override
        public Executor region(Location location) {
            throw new UnsupportedOperationException("not used by this test");
        }

        @Override
        public Executor region(World world, int chunkX, int chunkZ) {
            throw new UnsupportedOperationException("not used by this test");
        }

        @Override
        public Executor entity(Entity entity) {
            throw new UnsupportedOperationException("not used by this test");
        }
    }

    private static final class FakeHandle implements Handle<String> {

        private boolean absent;
        private boolean executed;

        @Override
        public boolean isPresent() {
            return !absent;
        }

        @Override
        public Optional<String> toOptional() {
            return absent ? Optional.empty() : Optional.of("value");
        }

        @Override
        public void ifPresent(Consumer<? super String> action) {
            if (!absent) {
                action.accept("value");
            }
        }

        @Override
        public TaskHandle execute(Runnable action) {
            if (absent) {
                throw new NoSuchElementException("absent");
            }
            executed = true;
            action.run();
            return new SimpleHandle();
        }
    }

    private static final class SimpleHandle implements TaskHandle {

        private final AtomicBoolean cancelled = new AtomicBoolean();

        @Override
        public void cancel() {
            cancelled.set(true);
        }

        @Override
        public boolean isCancelled() {
            return cancelled.get();
        }
    }
}
