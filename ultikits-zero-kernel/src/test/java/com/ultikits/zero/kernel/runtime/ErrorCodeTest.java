package com.ultikits.zero.kernel.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ErrorCodeTest {

    @Test
    void codesAreUniqueWellFormedAndDocumented() throws IllegalAccessException {
        Set<String> codes = new LinkedHashSet<>();
        for (Field field : ErrorCode.class.getFields()) {
            if (field.getType() != ErrorCode.class) {
                continue;
            }
            ErrorCode code = (ErrorCode) field.get(null);
            assertThat(code.code()).as(field.getName()).matches("ZERO-\\d{4}");
            assertThat(codes.add(code.code())).as("duplicate code %s", code.code()).isTrue();
            assertThat(code.summary()).as(field.getName()).isNotBlank();
            assertThat(code.tag()).isEqualTo("[" + code.code() + "]");
            assertThat(code.toString()).isEqualTo(code.code());
        }
        assertThat(codes).hasSizeGreaterThanOrEqualTo(19);
    }

    @Test
    void aggregatedDiagnosticsCarryEveryProblem() {
        ZeroException exception =
                new ZeroException(
                        List.of(
                                new Diagnostic(
                                        ErrorCode.DUPLICATE_ROUTE,
                                        "ShopCommand#buy",
                                        "duplicate buy route"),
                                new Diagnostic(
                                        ErrorCode.NON_PUBLIC_SUBCOMMAND,
                                        "ShopCommand#sell",
                                        "method is not public")));

        assertThat(exception.code()).isEqualTo(ErrorCode.DUPLICATE_ROUTE);
        assertThat(exception.diagnostics()).hasSize(2);
        assertThat(exception.getMessage())
                .contains("2 declaration error(s)")
                .contains("ZERO-1101")
                .contains("ZERO-1102");
    }
}
