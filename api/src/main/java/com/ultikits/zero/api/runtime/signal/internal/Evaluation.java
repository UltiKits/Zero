package com.ultikits.zero.api.runtime.signal.internal;

import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Ref;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * One evaluation of a computed value or an effect. It collects the dependencies read by the body,
 * the cleanup actions registered through {@link #onDispose(Runnable)}, and the writability rule.
 */
final class Evaluation implements Ref {

    private final SignalScopeImpl scope;
    private final GraphNode owner;
    private final boolean writable;
    private final Set<GraphNode> observed = new LinkedHashSet<>();
    private final List<Runnable> cleanups = new ArrayList<>();
    private boolean active = true;

    Evaluation(SignalScopeImpl scope, GraphNode owner, boolean writable) {
        this.scope = scope;
        this.owner = owner;
        this.writable = writable;
    }

    @Override
    public <T> T watch(ReadOnlySignal<T> signal) {
        Objects.requireNonNull(signal, "signal");
        ensureActive();
        if (signal instanceof TrackedSignal tracked) {
            record(tracked.node());
            @SuppressWarnings("unchecked")
            T value = (T) signal.get();
            return value;
        }
        throw SignalErrors.invalidDependency(
                "the signal is not owned by a SignalScope and cannot be tracked");
    }

    @Override
    public void onDispose(Runnable action) {
        Objects.requireNonNull(action, "action");
        ensureActive();
        cleanups.add(action);
    }

    void track(GraphNode node) {
        record(node);
    }

    boolean writable() {
        return writable;
    }

    GraphNode owner() {
        return owner;
    }

    /** Ends the evaluation and replaces the dependency edges found by this run. */
    void commit() {
        active = false;
        owner.replaceDependencies(observed);
    }

    /**
     * Runs the cleanup actions in reverse registration order; one failure does not stop the rest.
     */
    void runCleanups(Consumer<Throwable> failureSink) {
        for (int index = cleanups.size() - 1; index >= 0; index--) {
            Runnable cleanup = cleanups.get(index);
            try {
                cleanup.run();
            } catch (RuntimeException | Error failure) {
                failureSink.accept(failure);
            }
        }
        cleanups.clear();
    }

    private void record(GraphNode node) {
        ensureActive();
        if (!node.scope.isAncestorOrSelf(scope)) {
            throw SignalErrors.invalidDependency(
                    "a signal graph can only depend on its own scope or an ancestor scope");
        }
        if (node == owner) {
            throw SignalErrors.invalidDependency(
                    "a signal graph node cannot depend on itself: " + node.describe());
        }
        observed.add(node);
    }

    private void ensureActive() {
        if (!active) {
            throw SignalErrors.illegalOperation(
                    "the ref can only be used during its own signal evaluation");
        }
    }
}
