package com.ultikits.zero.kernel.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.internal.RegistrationLedger;
import org.junit.jupiter.api.Test;

class DiagnosticsTest {

    @Test
    void diagnosticsAggregateAndThrowOnce() {
        Diagnostics diagnostics = new Diagnostics();
        assertThat(diagnostics.hasErrors()).isFalse();
        assertThat(diagnostics.summary()).isEqualTo("0 declaration error(s)");
        diagnostics.add(ErrorCode.DUPLICATE_ROUTE, "Demo#buy", "duplicate");
        diagnostics.add(new Diagnostic(ErrorCode.NON_PUBLIC_SUBCOMMAND, "Demo#sell", "hidden"));
        assertThat(diagnostics.hasErrors()).isTrue();
        assertThat(diagnostics.count()).isEqualTo(2);
        assertThat(diagnostics.all()).hasSize(2);
        assertThatThrownBy(diagnostics::throwIfAny)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).diagnostics()).hasSize(2));
    }

    @Test
    void ledgerRunsCloseActionsInReverseAndReportsFailures() {
        RegistrationLedger ledger = new RegistrationLedger();
        StringBuilder order = new StringBuilder();
        ledger.add("first", () -> order.append("1"));
        ledger.add(
                "broken",
                () -> {
                    throw new IllegalStateException("cleanup failed");
                });
        ledger.add("last", () -> order.append("3"));
        assertThat(ledger.size()).isEqualTo(3);
        assertThat(ledger.closeAll()).hasSize(1);
        assertThat(order).hasToString("31");
        assertThat(ledger.isClosed()).isTrue();
        assertThat(ledger.closeAll()).isEmpty();
    }

    @Test
    void errorCodesExposeTheirStableShape() {
        assertThat(ErrorCode.LIFECYCLE_CLOSED.code()).isEqualTo("ZERO-5002");
        assertThat(ErrorCode.LIFECYCLE_CLOSED.tag()).isEqualTo("[ZERO-5002]");
        assertThat(ErrorCode.LIFECYCLE_CLOSED.summary()).isNotBlank();
        assertThat(ErrorCode.LIFECYCLE_CLOSED.toString()).isEqualTo("ZERO-5002");
    }
}
