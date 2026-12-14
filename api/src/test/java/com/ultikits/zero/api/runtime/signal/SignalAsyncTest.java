package com.ultikits.zero.api.runtime.signal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignalAsyncTest {

    private final List<Throwable> failures = new ArrayList<>();
    private SignalScope scope;
    private TestScheduler scheduler;

    @BeforeEach
    void createScope() {
        scope = SignalScope.create(() -> true, failures::add);
        scheduler = new TestScheduler();
    }

    @AfterEach
    void closeScope() {
        scheduler.close();
        scope.close();
    }

    @Test
    void publishesDataAfterTheAsynchronousLoad() {
        AsyncSignal<Integer> signal = scope.async(scheduler, () -> 42);

        assertThat(signal.isLoading()).isTrue();
        assertThat(scheduler.asyncPending()).isEqualTo(1);

        scheduler.runNextAsync();
        assertThat(scheduler.globalPending()).isEqualTo(1);
        scheduler.runGlobal();

        assertThat(signal.get()).isInstanceOf(AsyncValue.Data.class);
        assertThat(signal.get().data()).hasValue(42);
        assertThat(signal.isLoading()).isFalse();
    }

    @Test
    void publishesErrorWhenTheLoaderThrows() {
        AsyncSignal<Integer> signal =
                scope.async(
                        scheduler,
                        () -> {
                            throw new IllegalStateException("boom");
                        });

        scheduler.runNextAsync();
        scheduler.runGlobal();

        assertThat(signal.get()).isInstanceOf(AsyncValue.Error.class);
        assertThat(signal.get().error())
                .hasValueSatisfying(error -> assertThat(error).hasMessage("boom"));
        assertThat(signal.get().isLoading()).isFalse();
    }

    @Test
    void refreshKeepsThePreviousValueWhileLoading() {
        AtomicInteger loads = new AtomicInteger();
        AsyncSignal<Integer> signal = scope.async(scheduler, loads::incrementAndGet);

        scheduler.runNextAsync();
        scheduler.runGlobal();
        assertThat(signal.get().data()).hasValue(1);

        signal.refresh();
        assertThat(signal.get().isLoading()).isTrue();
        assertThat(signal.get().previousValue()).hasValue(1);

        scheduler.runNextAsync();
        scheduler.runGlobal();
        assertThat(signal.get().data()).hasValue(2);
    }

    @Test
    void refreshDiscardsTheSupersededLoad() {
        AsyncSignal<Integer> signal = scope.async(scheduler, () -> 1);

        signal.refresh();
        assertThat(scheduler.asyncPending()).isEqualTo(2);

        scheduler.runNextAsync();
        scheduler.runGlobal();
        assertThat(signal.isLoading()).isTrue();
        assertThat(signal.get().data()).isEmpty();

        scheduler.runNextAsync();
        scheduler.runGlobal();
        assertThat(signal.get().data()).hasValue(1);
    }

    @Test
    void effectsObserveTheTransitions() {
        List<AsyncValue<Integer>> seen = new ArrayList<>();
        AsyncSignal<Integer> signal = scope.async(scheduler, () -> 7);
        scope.effect(ref -> seen.add(ref.watch(signal)));

        assertThat(seen).hasSize(1);
        assertThat(seen.get(0).isLoading()).isTrue();

        scheduler.runNextAsync();
        scheduler.runGlobal();

        assertThat(seen).hasSize(2);
        assertThat(seen.get(1).data()).hasValue(7);
    }

    @Test
    void closingTheScopeStopsDelivery() {
        AsyncSignal<Integer> signal = scope.async(scheduler, () -> 1);

        scope.close();
        scheduler.runNextAsync();
        scheduler.runGlobal();

        assertCode(signal::get, ErrorCode.SIGNAL_DISPOSED);
    }

    @Test
    void refreshAfterCloseFails() {
        AsyncSignal<Integer> signal = scope.async(scheduler, () -> 1);
        scope.close();

        assertCode(signal::refresh, ErrorCode.SIGNAL_DISPOSED);
    }

    @Test
    void loaderRunsOnTheAsynchronousQueue() {
        AtomicInteger loads = new AtomicInteger();
        scope.async(
                scheduler,
                () -> {
                    loads.incrementAndGet();
                    return 1;
                });

        assertThat(loads).hasValue(0);
        scheduler.runNextAsync();
        assertThat(loads).hasValue(1);
    }

    private static void assertCode(ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(ZeroException.class)
                .satisfies(failure -> assertThat(((ZeroException) failure).code()).isSameAs(code));
    }
}
