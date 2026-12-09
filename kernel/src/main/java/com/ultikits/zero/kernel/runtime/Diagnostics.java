package com.ultikits.zero.kernel.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Collects declaration and activation problems so a start-up failure reports every problem at once
 * instead of stopping at the first one.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER} during DISCOVER
 * and VALIDATE; not shared across threads after validation.
 *
 * @since 0.1.0
 */
public final class Diagnostics {

    private final List<Diagnostic> diagnostics = new ArrayList<>();

    public void add(ErrorCode code, String location, String message) {
        diagnostics.add(new Diagnostic(code, location, message));
    }

    public void add(Diagnostic diagnostic) {
        diagnostics.add(Objects.requireNonNull(diagnostic, "diagnostic"));
    }

    public boolean hasErrors() {
        return !diagnostics.isEmpty();
    }

    public int count() {
        return diagnostics.size();
    }

    public List<Diagnostic> all() {
        return List.copyOf(diagnostics);
    }

    public void throwIfAny() {
        if (!diagnostics.isEmpty()) {
            throw new ZeroException(diagnostics);
        }
    }

    public String summary() {
        return diagnostics.size() + " declaration error(s)";
    }
}
