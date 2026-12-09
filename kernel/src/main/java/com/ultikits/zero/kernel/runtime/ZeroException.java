package com.ultikits.zero.kernel.runtime;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The single runtime exception type raised by UltiKits Zero. It always carries an {@link
 * ErrorCode}; a declaration failure additionally carries the aggregated diagnostics that caused it.
 *
 * @since 0.1.0
 */
public final class ZeroException extends RuntimeException {

    private final ErrorCode code;
    private final List<Diagnostic> diagnostics;

    public ZeroException(ErrorCode code, String message) {
        super(format(code, message));
        this.code = Objects.requireNonNull(code, "code");
        this.diagnostics = List.of();
    }

    public ZeroException(ErrorCode code, String message, Throwable cause) {
        super(format(code, message), cause);
        this.code = Objects.requireNonNull(code, "code");
        this.diagnostics = List.of();
    }

    /**
     * Creates an aggregated declaration failure. The caller must pass at least one diagnostic; the
     * first diagnostic's code becomes the exception code.
     */
    public ZeroException(List<Diagnostic> diagnostics) {
        super(aggregate(diagnostics));
        this.diagnostics = List.copyOf(diagnostics);
        this.code =
                diagnostics.isEmpty() ? ErrorCode.DECLARATION_FAILED : diagnostics.get(0).code();
    }

    /** The code associated with this failure. */
    public ErrorCode code() {
        return code;
    }

    /** The aggregated diagnostics; empty for runtime failures. */
    public List<Diagnostic> diagnostics() {
        return diagnostics;
    }

    private static String format(ErrorCode code, String message) {
        Objects.requireNonNull(code, "code");
        return code.code() + " " + (message == null ? code.summary() : message);
    }

    private static String aggregate(List<Diagnostic> diagnostics) {
        Objects.requireNonNull(diagnostics, "diagnostics");
        if (diagnostics.isEmpty()) {
            return ErrorCode.DECLARATION_FAILED.code() + " declaration failed";
        }
        return diagnostics.size()
                + " declaration error(s):\n"
                + diagnostics.stream().map(Diagnostic::format).collect(Collectors.joining("\n"));
    }
}
