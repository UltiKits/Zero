package com.ultikits.zero.api.runtime.signal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignalComputedTest {

    private final List<Throwable> failures = new ArrayList<>();
    private SignalScope scope;

    @BeforeEach
    void createScope() {
        scope = SignalScope.create(() -> true, failures::add);
    }

    @AfterEach
    void closeScope() {
        scope.close();
    }

    @Test
    void computedIsLazyAndMemoized() {
        Signal<Integer> count = scope.state(2);
        AtomicInteger computations = new AtomicInteger();
        ReadOnlySignal<Integer> doubled =
                scope.computed(
                        ref -> {
                            computations.incrementAndGet();
                            return count.get() * 2;
                        });

        assertThat(computations).hasValue(0);
        assertThat(doubled.get()).isEqualTo(4);
        assertThat(doubled.get()).isEqualTo(4);
        assertThat(computations).hasValue(1);

        count.set(3);
        assertThat(doubled.get()).isEqualTo(6);
        assertThat(computations).hasValue(2);
    }

    @Test
    void diamondDependsOnLatestValuesAndRecomputesOnce() {
        Signal<Integer> root = scope.state(1);
        AtomicInteger leftComputations = new AtomicInteger();
        AtomicInteger rightComputations = new AtomicInteger();
        ReadOnlySignal<Integer> left =
                scope.computed(
                        ref -> {
                            leftComputations.incrementAndGet();
                            return root.get() + 1;
                        });
        ReadOnlySignal<Integer> right =
                scope.computed(
                        ref -> {
                            rightComputations.incrementAndGet();
                            return root.get() * 2;
                        });
        ReadOnlySignal<Integer> sum = scope.computed(ref -> left.get() + right.get());

        assertThat(sum.get()).isEqualTo(4);
        root.set(2);
        assertThat(sum.get()).isEqualTo(7);
        assertThat(leftComputations).hasValue(2);
        assertThat(rightComputations).hasValue(2);
    }

    @Test
    void peekDoesNotCreateADependency() {
        Signal<Integer> root = scope.state(1);
        ReadOnlySignal<Integer> snapshot = scope.computed(ref -> root.peek() * 10);

        assertThat(snapshot.get()).isEqualTo(10);
        root.set(2);
        assertThat(snapshot.get()).isEqualTo(10);
        assertThat(snapshot.peek()).isEqualTo(10);
    }

    @Test
    void cleanupRunsBeforeRecomputeAndOnClose() {
        Signal<Integer> root = scope.state(1);
        AtomicInteger cleanups = new AtomicInteger();
        ReadOnlySignal<Integer> value =
                scope.computed(
                        ref -> {
                            ref.onDispose(cleanups::incrementAndGet);
                            return root.get();
                        });

        value.get();
        root.set(2);
        value.get();
        assertThat(cleanups).hasValue(1);

        scope.close();
        assertThat(cleanups).hasValue(2);
    }

    @Test
    void exceptionsPropagateAndRecover() {
        Signal<Boolean> fail = scope.state(true);
        Signal<Integer> root = scope.state(1);
        ReadOnlySignal<Integer> value =
                scope.computed(
                        ref -> {
                            if (fail.get()) {
                                throw new IllegalStateException("boom");
                            }
                            return root.get();
                        });

        assertThatThrownBy(value::get).isInstanceOf(IllegalStateException.class).hasMessage("boom");

        fail.set(false);
        assertThat(value.get()).isEqualTo(1);
    }

    @Test
    void writesInsideComputedFail() {
        Signal<Integer> root = scope.state(1);
        ReadOnlySignal<Integer> value =
                scope.computed(
                        ref -> {
                            root.set(2);
                            return 1;
                        });

        assertCode(value::get, ErrorCode.SIGNAL_ILLEGAL_OPERATION);
    }

    @Test
    void cyclesAreRejected() {
        AtomicReference<ReadOnlySignal<Integer>> self = new AtomicReference<>();
        ReadOnlySignal<Integer> value = scope.computed(ref -> self.get().get() + 1);
        self.set(value);

        assertCode(value::get, ErrorCode.SIGNAL_INVALID_DEPENDENCY);
    }

    @Test
    void dependenciesAreReplacedWhenTheBranchChanges() {
        Signal<Boolean> useLeft = scope.state(true);
        Signal<Integer> left = scope.state(1);
        Signal<Integer> right = scope.state(2);
        ReadOnlySignal<Integer> value =
                scope.computed(ref -> useLeft.get() ? left.get() : right.get());
        AtomicInteger runs = new AtomicInteger();
        scope.effect(
                ref -> {
                    ref.watch(value);
                    runs.incrementAndGet();
                });
        assertThat(value.get()).isEqualTo(1);

        useLeft.set(false);
        assertThat(value.get()).isEqualTo(2);
        int runsAfterSwitch = runs.get();

        left.set(10);
        assertThat(value.get()).isEqualTo(2);
        assertThat(runs).hasValue(runsAfterSwitch);

        right.set(20);
        assertThat(value.get()).isEqualTo(20);
        assertThat(runs).hasValue(runsAfterSwitch + 1);
    }

    @Test
    void crossScopeWatchIsRejected() {
        SignalScope child = scope.fork();
        Signal<Integer> foreign = child.state(1);
        ReadOnlySignal<Integer> value = scope.computed(ref -> ref.watch(foreign));

        assertCode(value::get, ErrorCode.SIGNAL_INVALID_DEPENDENCY);
        child.close();
    }

    private static void assertCode(ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(ZeroException.class)
                .satisfies(failure -> assertThat(((ZeroException) failure).code()).isSameAs(code));
    }
}
