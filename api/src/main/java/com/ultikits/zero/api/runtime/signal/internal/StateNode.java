package com.ultikits.zero.api.runtime.signal.internal;

import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Signal;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** The writable state node. Reads are snapshots and may happen on any thread. */
final class StateNode<T> extends GraphNode implements Signal<T>, TrackedSignal {

    private final BiPredicate<T, T> equality;
    private volatile T value;

    StateNode(SignalScopeImpl scope, long id, T initial, BiPredicate<T, T> equality) {
        super(scope, id);
        this.value = Objects.requireNonNull(initial, "initial");
        this.equality = Objects.requireNonNull(equality, "equality");
    }

    @Override
    public T get() {
        errorIfDisposed();
        SignalEngine engine = scope.engine();
        if (engine.isGlobalThread() && engine.isEvaluating()) {
            engine.currentEvaluation().track(this);
        }
        return value;
    }

    @Override
    public T peek() {
        errorIfDisposed();
        return value;
    }

    @Override
    public void set(T next) {
        scope.checkGlobal("set a signal");
        scope.checkOpen();
        errorIfDisposed();
        scope.checkWritable();
        Objects.requireNonNull(next, "value");
        T current = value;
        if (equality.test(current, next)) {
            return;
        }
        value = next;
        scope.propagate(this);
    }

    @Override
    public void update(UnaryOperator<T> update) {
        scope.checkGlobal("update a signal");
        scope.checkOpen();
        errorIfDisposed();
        scope.checkWritable();
        Objects.requireNonNull(update, "update");
        set(update.apply(value));
    }

    @Override
    public ReadOnlySignal<T> asReadOnly() {
        errorIfDisposed();
        return this;
    }

    @Override
    public GraphNode node() {
        return this;
    }

    @Override
    String describe() {
        return scope.path() + " state signal #" + id();
    }

    @Override
    void disposeNode(Consumer<Throwable> failureSink) {
        if (isDisposed()) {
            return;
        }
        markDisposed();
        detach();
    }

    private void errorIfDisposed() {
        if (isDisposed()) {
            throw SignalErrors.disposed(describe());
        }
    }
}
