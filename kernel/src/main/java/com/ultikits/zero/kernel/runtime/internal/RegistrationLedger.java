package com.ultikits.zero.kernel.runtime.internal;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * Records every activation effect with its inverse. Closing runs the inverses in reverse order and
 * keeps going after a failure, so one broken cleanup does not leak the rest.
 */
public final class RegistrationLedger {

    private final Deque<Entry> entries = new ArrayDeque<>();
    private boolean closed;

    public synchronized void add(String description, Runnable closeAction) {
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(closeAction, "closeAction");
        if (closed) {
            throw new ZeroException(ErrorCode.LIFECYCLE_CLOSED, "registration ledger is closed");
        }
        entries.push(new Entry(description, closeAction));
    }

    /**
     * Runs every inverse in reverse registration order. Idempotent; a second call returns an empty
     * list. The returned failures let the runtime log them without swallowing cleanup errors.
     */
    public synchronized List<Failure> closeAll() {
        if (closed) {
            return List.of();
        }
        closed = true;
        List<Failure> failures = new ArrayList<>();
        while (!entries.isEmpty()) {
            Entry entry = entries.pop();
            try {
                entry.closeAction().run();
            } catch (RuntimeException | Error failure) {
                failures.add(new Failure(entry.description(), failure));
            }
        }
        return List.copyOf(failures);
    }

    public synchronized int size() {
        return entries.size();
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    /** A cleanup action that failed; the remaining actions still run. */
    public record Failure(String description, Throwable cause) {}

    private record Entry(String description, Runnable closeAction) {}
}
