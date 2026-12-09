package com.ultikits.zero.kernel.runtime.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RegistrationLedgerTest {

    @Test
    void closesInReverseOrderAndContinuesAfterAFailure() {
        List<String> events = new ArrayList<>();
        RegistrationLedger ledger = new RegistrationLedger();
        ledger.add("first", () -> events.add("first"));
        ledger.add("second", () -> events.add("second"));
        ledger.add(
                "boom",
                () -> {
                    throw new IllegalStateException("boom");
                });
        ledger.add("third", () -> events.add("third"));

        List<RegistrationLedger.Failure> failures = ledger.closeAll();

        assertThat(events).containsExactly("third", "second", "first");
        assertThat(failures)
                .extracting(RegistrationLedger.Failure::description)
                .containsExactly("boom");
        assertThat(ledger.size()).isZero();
        assertThat(ledger.closeAll()).isEmpty();
    }

    @Test
    void registeringAfterCloseIsRejected() {
        RegistrationLedger ledger = new RegistrationLedger();
        ledger.closeAll();

        assertThatThrownBy(() -> ledger.add("late", () -> {}))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
    }
}
