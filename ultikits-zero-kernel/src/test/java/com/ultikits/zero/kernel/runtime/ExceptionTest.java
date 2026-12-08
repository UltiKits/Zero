package com.ultikits.zero.kernel.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExceptionTest {

    @Test
    void runtimeExceptionsCarryTheirCodeAndMessage() {
        ZeroException direct = new ZeroException(ErrorCode.LIFECYCLE_CLOSED, "closed");
        assertThat(direct.code()).isEqualTo(ErrorCode.LIFECYCLE_CLOSED);
        assertThat(direct.getMessage()).contains("ZERO-5002").contains("closed");
        assertThat(direct.diagnostics()).isEmpty();

        ZeroException caused =
                new ZeroException(
                        ErrorCode.DATA_WRITE_FAILED,
                        "write failed",
                        new IllegalStateException("disk"));
        assertThat(caused.getCause()).isInstanceOf(IllegalStateException.class);

        ZeroException empty = new ZeroException(java.util.List.of());
        assertThat(empty.code()).isEqualTo(ErrorCode.DECLARATION_FAILED);
        assertThat(new Diagnostic(ErrorCode.DUPLICATE_ROUTE, "Demo#buy", "dup").format())
                .contains("ZERO-1101")
                .contains("Demo#buy");
    }
}
