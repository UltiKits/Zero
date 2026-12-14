package com.ultikits.zero.api.runtime.signal.internal;

import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Ref;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A lazy, memoized value. Evaluation is pull-based and runs on the global thread. */
final class ComputedNode<T> extends GraphNode implements ReadOnlySignal<T>, TrackedSignal {

    private final Function<Ref, T> computation;
    private Evaluation lastEvaluation;
    private T cached;
    private boolean computedOnce;
    private boolean dirty = true;

    ComputedNode(SignalScopeImpl scope, long id, Function<Ref, T> computation) {
        super(scope, id);
        this.computation = Objects.requireNonNull(computation, "computation");
    }

    @Override
    public T get() {
        SignalEngine engine = scope.engine();
        engine.checkGlobal("read a computed signal");
        errorIfDisposed();
        if (engine.isEvaluating()) {
            engine.currentEvaluation().track(this);
        }
        return value();
    }

    @Override
    public T peek() {
        scope.engine().checkGlobal("read a computed signal");
        errorIfDisposed();
        return value();
    }

    private T value() {
        if (!dirty && computedOnce) {
            return cached;
        }
        if (scope.isOnStack(this)) {
            throw SignalErrors.invalidDependency(
                    "a computed signal depends on itself: " + describe());
        }
        if (lastEvaluation != null) {
            lastEvaluation.runCleanups(
                    failure -> scope.reportFailure(SignalErrors.effectFailed(describe(), failure)));
        }
        Evaluation evaluation = scope.beginEvaluation(this, false);
        T next;
        try {
            next = Objects.requireNonNull(computation.apply(evaluation), "computed value");
        } catch (RuntimeException | Error failure) {
            dirty = true;
            computedOnce = false;
            throw failure;
        } finally {
            scope.endEvaluation(evaluation);
            lastEvaluation = evaluation;
        }
        cached = next;
        computedOnce = true;
        dirty = false;
        return next;
    }

    @Override
    void invalidate() {
        dirty = true;
    }

    @Override
    public GraphNode node() {
        return this;
    }

    @Override
    String describe() {
        return scope.path() + " computed signal #" + id();
    }

    @Override
    void disposeNode(Consumer<Throwable> failureSink) {
        if (isDisposed()) {
            return;
        }
        markDisposed();
        if (lastEvaluation != null) {
            lastEvaluation.runCleanups(failureSink);
        }
        detach();
    }

    private void errorIfDisposed() {
        if (isDisposed()) {
            throw SignalErrors.disposed(describe());
        }
    }
}
