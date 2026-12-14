package com.ultikits.zero.api.runtime.signal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignalThreadingTest {

    private final AtomicBoolean globalThread = new AtomicBoolean(true);
    private final List<Throwable> failures = new ArrayList<>();
    private SignalScope scope;
    private Signal<Integer> state;
    private ReadOnlySignal<Integer> computed;

    @BeforeEach
    void createScope() {
        scope = SignalScope.create(globalThread::get, failures::add);
        state = scope.state(1);
        computed = scope.computed(ref -> state.get() * 2);
        computed.get();
    }

    @AfterEach
    void closeScope() {
        globalThread.set(true);
        scope.close();
    }

    @Test
    void writesRequireTheGlobalThread() {
        globalThread.set(false);

        assertCode(() -> state.set(2), ErrorCode.SIGNAL_OFF_THREAD);
        assertThat(state.get()).isEqualTo(1);
    }

    @Test
    void computedReadsRequireTheGlobalThread() {
        globalThread.set(false);

        assertCode(computed::get, ErrorCode.SIGNAL_OFF_THREAD);
        assertCode(computed::peek, ErrorCode.SIGNAL_OFF_THREAD);
    }

    @Test
    void scopeOperationsRequireTheGlobalThread() {
        globalThread.set(false);

        assertCode(() -> scope.state(1), ErrorCode.SIGNAL_OFF_THREAD);
        assertCode(() -> scope.computed(ref -> 1), ErrorCode.SIGNAL_OFF_THREAD);
        assertCode(() -> scope.effect(ref -> {}), ErrorCode.SIGNAL_OFF_THREAD);
        assertCode(() -> scope.batch(() -> {}), ErrorCode.SIGNAL_OFF_THREAD);
        assertCode(scope::fork, ErrorCode.SIGNAL_OFF_THREAD);
        assertCode(scope::close, ErrorCode.SIGNAL_OFF_THREAD);
    }

    @Test
    void stateSignalsAreReadableOffThread() {
        globalThread.set(false);

        assertThat(state.get()).isEqualTo(1);
        assertThat(state.peek()).isEqualTo(1);
    }

    @Test
    void asyncCreationRequiresTheGlobalThread() {
        globalThread.set(false);
        TestScheduler scheduler = new TestScheduler();

        assertCode(() -> scope.async(scheduler, () -> 1), ErrorCode.SIGNAL_OFF_THREAD);
    }

    private static void assertCode(ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOf(ZeroException.class)
                .satisfies(failure -> assertThat(((ZeroException) failure).code()).isSameAs(code));
    }
}
