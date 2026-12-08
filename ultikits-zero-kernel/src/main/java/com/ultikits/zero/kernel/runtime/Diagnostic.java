package com.ultikits.zero.kernel.runtime;

import java.util.Objects;

/**
 * One declaration or activation problem, with a code, a source location and a human-readable
 * message. Diagnostics are aggregated before activation so the operator sees every problem in one
 * start-up report.
 *
 * @since 0.1.0
 */
public record Diagnostic(ErrorCode code, String location, String message) {

    public Diagnostic {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(message, "message");
    }

    /** A single-line rendering used in aggregated reports and logs. */
    public String format() {
        return code.code() + " " + location + ": " + message;
    }
}
