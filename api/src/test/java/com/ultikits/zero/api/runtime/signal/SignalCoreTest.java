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

class SignalCoreTest {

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
    void statePublishesWritesAndUpdates() {
        Signal<Integer> count = scope.state(1);

        assertThat(count.get()).isEqualTo(1);
        count.set(2);
        assertThat(count.get()).isEqualTo(2);
        count.update(value -> value + 3);
        assertThat(count.get()).isEqualTo(5);
        assertThat(count.peek()).isEqualTo(5);
    }

    @Test
    void equalWritesDoNotNotify() {
        Signal<String> name = scope.state("Ada");
        AtomicInteger runs = new AtomicInteger();
        scope.effect(
                ref -> {
                    ref.watch(name);
                    runs.incrementAndGet();
                });

        name.set("Ada");
        assertThat(runs).hasValue(1);
        name.set("Grace");
        assertThat(runs).hasValue(2);
    }

    @Test
    void customEqualitySuppressesCaseChanges() {
        Signal<String> name = scope.state("Ada", String::equalsIgnoreCase);
        AtomicInteger runs = new AtomicInteger();
        scope.effect(
                ref -> {
                    ref.watch(name);
                    runs.incrementAndGet();
                });

        name.set("ADA");
        assertThat(runs).hasValue(1);
        name.set("Grace");
        assertThat(runs).hasValue(2);
    }

    @Test
    void readOnlyViewSharesTheNode() {
        Signal<Integer> count = scope.state(1);
        ReadOnlySignal<Integer> view = count.asReadOnly();

        count.set(2);

        assertThat(view.get()).isEqualTo(2);
        assertThat(view.peek()).isEqualTo(2);
    }

    @Test
    void nullValuesAreRejected() {
        assertThatThrownBy(() -> scope.state(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> scope.state(null, (left, right) -> true))
                .isInstanceOf(NullPointerException.class);
        ReadOnlySignal<Object> missing = scope.computed(ref -> null);
        assertThatThrownBy(missing::get).isInstanceOf(NullPointerException.class);
        Signal<String> value = scope.state("x");
        assertThatThrownBy(() -> value.set(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> value.update(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void disposedSignalThrows() {
        Signal<Integer> count = scope.state(1);
        scope.close();

        assertCode(count::get, ErrorCode.SIGNAL_DISPOSED);
        assertCode(count::peek, ErrorCode.SIGNAL_DISPOSED);
        assertCode(() -> count.set(2), ErrorCode.SIGNAL_DISPOSED);
        assertCode(count::asReadOnly, ErrorCode.SIGNAL_DISPOSED);
    }

    private static void assertCode(ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(ZeroException.class)
                .satisfies(failure -> assertThat(((ZeroException) failure).code()).isSameAs(code));
    }
}
