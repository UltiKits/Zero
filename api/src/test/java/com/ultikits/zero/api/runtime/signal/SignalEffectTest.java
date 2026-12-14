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

class SignalEffectTest {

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
    void effectRunsImmediatelyAndOnChange() {
        Signal<Integer> value = scope.state(1);
        List<Integer> seen = new ArrayList<>();
        scope.effect(ref -> seen.add(ref.watch(value)));

        assertThat(seen).containsExactly(1);
        value.set(2);
        assertThat(seen).containsExactly(1, 2);
    }

    @Test
    void batchCoalescesNotifications() {
        Signal<Integer> first = scope.state(1);
        Signal<Integer> second = scope.state(1);
        AtomicInteger runs = new AtomicInteger();
        scope.effect(
                ref -> {
                    ref.watch(first);
                    ref.watch(second);
                    runs.incrementAndGet();
                });

        scope.batch(
                () -> {
                    first.set(2);
                    second.set(2);
                });

        assertThat(runs).hasValue(2);
    }

    @Test
    void nestedBatchesFlushOnce() {
        Signal<Integer> value = scope.state(1);
        AtomicInteger runs = new AtomicInteger();
        scope.effect(
                ref -> {
                    ref.watch(value);
                    runs.incrementAndGet();
                });

        scope.batch(
                () ->
                        scope.batch(
                                () -> {
                                    value.set(2);
                                    value.set(3);
                                }));

        assertThat(runs).hasValue(2);
    }

    @Test
    void effectCanWriteAnotherSignal() {
        Signal<Integer> source = scope.state(1);
        Signal<Integer> mirror = scope.state(0);
        List<Integer> seen = new ArrayList<>();
        scope.effect(ref -> mirror.set(ref.watch(source)));
        scope.effect(ref -> seen.add(ref.watch(mirror)));

        assertThat(seen).containsExactly(1);
        source.set(2);
        assertThat(seen).containsExactly(1, 2);
    }

    @Test
    void cleanupRunsBeforeRerunAndOnDispose() {
        Signal<Integer> value = scope.state(1);
        AtomicInteger cleanups = new AtomicInteger();
        Subscription subscription =
                scope.effect(
                        ref -> {
                            ref.watch(value);
                            ref.onDispose(cleanups::incrementAndGet);
                        });

        value.set(2);
        assertThat(cleanups).hasValue(1);
        subscription.dispose();
        assertThat(cleanups).hasValue(2);
    }

    @Test
    void firstRunFailureIsDisposedAndRethrown() {
        assertCode(
                () ->
                        scope.effect(
                                ref -> {
                                    throw new IllegalStateException("boom");
                                }),
                ErrorCode.SIGNAL_EFFECT_FAILED);

        assertThat(failures).isEmpty();
        assertThat(scope.closeWithFailures()).isEmpty();
    }

    @Test
    void laterFailureIsReportedAndTheEffectSurvives() {
        Signal<Integer> value = scope.state(1);
        scope.effect(
                ref -> {
                    int current = ref.watch(value);
                    if (current == 2) {
                        throw new IllegalStateException("boom");
                    }
                });

        value.set(2);
        assertThat(failures).hasSize(1);
        assertThat(((ZeroException) failures.get(0)).code())
                .isSameAs(ErrorCode.SIGNAL_EFFECT_FAILED);
        assertThat(failures.get(0)).hasCauseInstanceOf(IllegalStateException.class);

        value.set(3);
        assertThat(failures).hasSize(1);
    }

    @Test
    void selfInvalidatingEffectIsStopped() {
        Signal<Integer> value = scope.state(0);
        scope.effect(
                ref -> {
                    int current = ref.watch(value);
                    if (current > 0) {
                        value.set(current + 1);
                    }
                });

        value.set(1);

        assertThat(failures).hasSize(1);
        assertThat(((ZeroException) failures.get(0)).code())
                .isSameAs(ErrorCode.SIGNAL_UPDATE_DID_NOT_SETTLE);
    }

    @Test
    void refCannotBeUsedAfterItsEvaluation() {
        Signal<Integer> value = scope.state(1);
        AtomicReference<Ref> captured = new AtomicReference<>();
        scope.effect(
                ref -> {
                    captured.set(ref);
                    ref.watch(value);
                });

        assertCode(() -> captured.get().onDispose(() -> {}), ErrorCode.SIGNAL_ILLEGAL_OPERATION);
        assertCode(() -> captured.get().watch(value), ErrorCode.SIGNAL_ILLEGAL_OPERATION);
    }

    @Test
    void watchOutsideAnEvaluationIsRejected() {
        Signal<Integer> value = scope.state(1);
        AtomicReference<Ref> captured = new AtomicReference<>();
        scope.effect(
                ref -> {
                    captured.set(ref);
                    ref.watch(value);
                });

        assertCode(() -> captured.get().watch(value), ErrorCode.SIGNAL_ILLEGAL_OPERATION);
    }

    @Test
    void batchFlushesEvenWhenTheActionThrows() {
        Signal<Integer> value = scope.state(1);
        AtomicInteger runs = new AtomicInteger();
        scope.effect(
                ref -> {
                    ref.watch(value);
                    runs.incrementAndGet();
                });

        assertThatThrownBy(
                        () ->
                                scope.batch(
                                        () -> {
                                            value.set(2);
                                            throw new IllegalStateException("boom");
                                        }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(runs).hasValue(2);
        assertThat(value.get()).isEqualTo(2);
    }

    private static void assertCode(ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(ZeroException.class)
                .satisfies(failure -> assertThat(((ZeroException) failure).code()).isSameAs(code));
    }
}
