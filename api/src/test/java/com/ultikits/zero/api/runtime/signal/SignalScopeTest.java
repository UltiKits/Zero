package com.ultikits.zero.api.runtime.signal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignalScopeTest {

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
    void childCloseDoesNotAffectTheParent() {
        Signal<Integer> parentValue = scope.state(1);
        SignalScope child = scope.fork();
        Signal<Integer> childValue = child.state(1);
        List<String> order = new ArrayList<>();
        scope.effect(
                ref -> {
                    ref.watch(parentValue);
                    ref.onDispose(() -> order.add("parent"));
                });
        child.effect(
                ref -> {
                    ref.watch(childValue);
                    ref.onDispose(() -> order.add("child"));
                });

        child.close();

        assertThat(order).containsExactly("child");
        assertThat(parentValue.get()).isEqualTo(1);
        assertCode(childValue::get, ErrorCode.SIGNAL_DISPOSED);

        scope.close();
        assertThat(order).containsExactly("child", "parent");
    }

    @Test
    void parentCloseDisposesChildrenFirst() {
        SignalScope child = scope.fork();
        Signal<Integer> childValue = child.state(1);
        Signal<Integer> parentValue = scope.state(1);
        List<String> order = new ArrayList<>();
        scope.effect(
                ref -> {
                    ref.watch(parentValue);
                    ref.onDispose(() -> order.add("parent"));
                });
        child.effect(
                ref -> {
                    ref.watch(childValue);
                    ref.onDispose(() -> order.add("child"));
                });

        scope.close();

        assertThat(order).containsExactly("child", "parent");
        assertCode(childValue::get, ErrorCode.SIGNAL_DISPOSED);
    }

    @Test
    void closeIsIdempotent() {
        scope.close();

        assertThat(scope.isClosed()).isTrue();
        assertThat(scope.closeWithFailures()).isEmpty();
    }

    @Test
    void nodesDisposeInReverseCreationOrder() {
        List<String> order = new ArrayList<>();
        Signal<Integer> first = scope.state(1);
        Signal<Integer> second = scope.state(2);
        scope.effect(
                ref -> {
                    ref.watch(first);
                    ref.onDispose(() -> order.add("first"));
                });
        scope.effect(
                ref -> {
                    ref.watch(second);
                    ref.onDispose(() -> order.add("second"));
                });

        scope.close();

        assertThat(order).containsExactly("second", "first");
    }

    @Test
    void scopeClosesInTryWithResources() {
        Signal<Integer> value;
        try (SignalScope child = scope.fork()) {
            value = child.state(1);
            assertThat(value.get()).isEqualTo(1);
        }

        assertCode(value::get, ErrorCode.SIGNAL_DISPOSED);
    }

    @Test
    void namedScopesAppearInFailureLocations() {
        SignalScope cart = scope.fork("cart");
        Signal<Integer> value = cart.state(1);
        cart.effect(
                ref -> {
                    ref.watch(value);
                    ref.onDispose(
                            () -> {
                                throw new IllegalStateException("boom");
                            });
                });

        List<SignalScope.Failure> collected = cart.closeWithFailures();

        assertThat(collected).hasSize(1);
        assertThat(collected.get(0).location()).startsWith("root/cart");
        assertThatThrownBy(() -> scope.fork(" ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void closeCollectsCleanupFailuresAndContinues() {
        Signal<Integer> value = scope.state(1);
        scope.effect(
                ref -> {
                    ref.watch(value);
                    ref.onDispose(
                            () -> {
                                throw new IllegalStateException("cleanup");
                            });
                });

        List<SignalScope.Failure> collected = scope.closeWithFailures();

        assertThat(collected).hasSize(1);
        assertThat(collected.get(0).cause()).isInstanceOf(IllegalStateException.class);
        assertThat(failures).hasSize(1);
        assertThat(((ZeroException) failures.get(0)).code())
                .isSameAs(ErrorCode.SIGNAL_DISPOSE_FAILED);
    }

    @Test
    void closeCallbacksRunInReverseRegistrationOrder() {
        List<String> order = new ArrayList<>();
        scope.onClose(() -> order.add("first"));
        scope.onClose(() -> order.add("second"));

        scope.close();

        assertThat(order).containsExactly("second", "first");
    }

    @Test
    void disposedCloseCallbackDoesNotRun() {
        List<String> order = new ArrayList<>();
        Subscription subscription = scope.onClose(() -> order.add("run"));

        subscription.dispose();
        scope.close();

        assertThat(order).isEmpty();
    }

    @Test
    void operationsAfterCloseFail() {
        scope.close();

        assertCode(() -> scope.state(1), ErrorCode.SIGNAL_DISPOSED);
        assertCode(() -> scope.computed(ref -> 1), ErrorCode.SIGNAL_DISPOSED);
        assertCode(() -> scope.effect(ref -> {}), ErrorCode.SIGNAL_DISPOSED);
        assertCode(() -> scope.batch(() -> {}), ErrorCode.SIGNAL_DISPOSED);
        assertCode(scope::fork, ErrorCode.SIGNAL_DISPOSED);
        assertCode(() -> scope.onClose(() -> {}), ErrorCode.SIGNAL_DISPOSED);
        assertCode(() -> scope.async(new TestScheduler(), () -> 1), ErrorCode.SIGNAL_DISPOSED);
    }

    @Test
    void closeDuringBatchIsRejected() {
        assertCode(() -> scope.batch(scope::close), ErrorCode.SIGNAL_ILLEGAL_OPERATION);
    }

    @Test
    void closeInsideEffectIsReported() {
        Signal<Integer> value = scope.state(1);
        scope.effect(
                ref -> {
                    if (ref.watch(value) == 2) {
                        scope.close();
                    }
                });

        value.set(2);

        assertThat(failures).hasSize(1);
        assertThat(((ZeroException) failures.get(0)).code())
                .isSameAs(ErrorCode.SIGNAL_EFFECT_FAILED);
        assertThat(failures.get(0)).hasCauseInstanceOf(ZeroException.class);
        assertThat(((ZeroException) failures.get(0).getCause()).code())
                .isSameAs(ErrorCode.SIGNAL_ILLEGAL_OPERATION);
    }

    @Test
    void foreignSignalCannotBeWatched() {
        ReadOnlySignal<Integer> foreign =
                new ReadOnlySignal<>() {
                    @Override
                    public Integer get() {
                        return 1;
                    }

                    @Override
                    public Integer peek() {
                        return 1;
                    }
                };
        ReadOnlySignal<Integer> value = scope.computed(ref -> ref.watch(foreign));

        assertCode(value::get, ErrorCode.SIGNAL_INVALID_DEPENDENCY);
    }

    @Test
    void disposingAnEffectAfterCloseFails() {
        Signal<Integer> value = scope.state(1);
        Subscription subscription = scope.effect(ref -> ref.watch(value));
        scope.close();

        assertCode(subscription::dispose, ErrorCode.SIGNAL_DISPOSED);
    }

    private static void assertCode(ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(ZeroException.class)
                .satisfies(failure -> assertThat(((ZeroException) failure).code()).isSameAs(code));
    }
}
