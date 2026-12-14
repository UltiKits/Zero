package com.ultikits.zero.api.runtime.signal.internal;

import com.ultikits.zero.api.runtime.signal.Subscription;
import java.util.Objects;

/** A {@link SignalScope#onClose(Runnable)} registration. */
final class CloseHook implements Subscription {

    private final SignalScopeImpl scope;
    private final Runnable action;
    private final String description;
    private boolean disposed;

    CloseHook(SignalScopeImpl scope, Runnable action, String description) {
        this.scope = Objects.requireNonNull(scope, "scope");
        this.action = Objects.requireNonNull(action, "action");
        this.description = Objects.requireNonNull(description, "description");
    }

    @Override
    public void dispose() {
        scope.disposeHook(this);
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    void markRun() {
        disposed = true;
    }

    Runnable action() {
        return action;
    }

    String description() {
        return description;
    }
}
