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

/** A child scope owns short-lived state but may derive from its ancestors. */
class SignalCompositionTest {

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
    void childComputedWatchesAncestorState() {
        Signal<Integer> price = scope.state(10);
        SignalScope cart = scope.fork();
        Signal<Integer> quantity = cart.state(2);
        ReadOnlySignal<Integer> total =
                cart.computed(ref -> ref.watch(price) * ref.watch(quantity));

        assertThat(total.get()).isEqualTo(20);
        price.set(12);
        assertThat(total.get()).isEqualTo(24);
        quantity.set(3);
        assertThat(total.get()).isEqualTo(36);

        cart.close();
    }

    @Test
    void childComputedAutoTracksAnAncestorGet() {
        Signal<Integer> price = scope.state(10);
        SignalScope cart = scope.fork();
        ReadOnlySignal<Integer> doubled = cart.computed(ref -> price.get() * 2);

        assertThat(doubled.get()).isEqualTo(20);
        price.set(11);
        assertThat(doubled.get()).isEqualTo(22);

        cart.close();
    }

    @Test
    void childEffectReactsToAncestorWritesAndBatches() {
        Signal<Integer> price = scope.state(10);
        SignalScope cart = scope.fork();
        Signal<Integer> quantity = cart.state(1);
        List<Integer> totals = new ArrayList<>();
        cart.effect(ref -> totals.add(ref.watch(quantity) * ref.watch(price)));

        assertThat(totals).containsExactly(10);

        scope.batch(
                () -> {
                    price.set(20);
                    quantity.set(2);
                });

        assertThat(totals).containsExactly(10, 40);

        cart.close();
    }

    @Test
    void parentCannotWatchAChild() {
        SignalScope child = scope.fork();
        Signal<Integer> childValue = child.state(1);
        ReadOnlySignal<Integer> value = scope.computed(ref -> ref.watch(childValue));

        assertCode(value::get, ErrorCode.SIGNAL_INVALID_DEPENDENCY);
        child.close();
    }

    @Test
    void siblingScopesAreIndependent() {
        SignalScope left = scope.fork();
        SignalScope right = scope.fork();
        Signal<Integer> leftValue = left.state(1);
        ReadOnlySignal<Integer> rightValue = right.computed(ref -> ref.watch(leftValue));

        assertCode(rightValue::get, ErrorCode.SIGNAL_INVALID_DEPENDENCY);
        left.close();
        right.close();
    }

    @Test
    void closingAChildDetachesAncestorDependencies() {
        Signal<Integer> price = scope.state(10);
        SignalScope cart = scope.fork();
        AtomicInteger runs = new AtomicInteger();
        cart.effect(
                ref -> {
                    ref.watch(price);
                    runs.incrementAndGet();
                });

        assertThat(runs).hasValue(1);
        cart.close();
        price.set(11);

        assertThat(runs).hasValue(1);
        assertThat(price.get()).isEqualTo(11);
    }

    @Test
    void computedChainAcrossScopesWorks() {
        Signal<Integer> price = scope.state(10);
        ReadOnlySignal<Integer> taxed = scope.computed(ref -> ref.watch(price) * 3 / 2);
        SignalScope cart = scope.fork();
        Signal<Integer> quantity = cart.state(2);
        ReadOnlySignal<Integer> total =
                cart.computed(ref -> ref.watch(quantity) * ref.watch(taxed));

        assertThat(total.get()).isEqualTo(30);
        price.set(20);
        assertThat(total.get()).isEqualTo(60);

        cart.close();
    }

    private static void assertCode(ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(ZeroException.class)
                .satisfies(failure -> assertThat(((ZeroException) failure).code()).isSameAs(code));
    }
}
