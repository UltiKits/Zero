package com.ultikits.zero.api.runtime.signal.internal;

import com.ultikits.zero.api.runtime.signal.Ref;
import com.ultikits.zero.api.runtime.signal.Subscription;
import java.util.Objects;
import java.util.function.Consumer;

/** A reactive side effect. It runs immediately and again after any dependency changed. */
final class EffectNode extends GraphNode implements Subscription {

    private final Consumer<Ref> body;
    private Evaluation lastEvaluation;
    private boolean running;

    EffectNode(SignalScopeImpl scope, long id, Consumer<Ref> body) {
        super(scope, id);
        this.body = Objects.requireNonNull(body, "body");
    }

    @Override
    public void dispose() {
        scope.checkGlobal("dispose an effect");
        scope.checkOpen();
        scope.checkNoEvaluation("dispose an effect");
        disposeInternal(
                failure -> scope.reportFailure(SignalErrors.effectFailed(describe(), failure)));
    }

    void runFirst() {
        run(true);
    }

    void runFromFlush() {
        if (isDisposed()) {
            return;
        }
        run(false);
    }

    private void run(boolean first) {
        if (isDisposed()) {
            return;
        }
        if (running) {
            throw SignalErrors.illegalOperation("the effect is already running: " + describe());
        }
        if (lastEvaluation != null) {
            lastEvaluation.runCleanups(
                    failure -> scope.reportFailure(SignalErrors.effectFailed(describe(), failure)));
        }
        running = true;
        Evaluation evaluation = scope.beginEvaluation(this, true);
        try {
            body.accept(evaluation);
        } catch (RuntimeException | Error failure) {
            if (first) {
                throw failure;
            }
            scope.reportFailure(SignalErrors.effectFailed(describe(), failure));
        } finally {
            running = false;
            scope.endEvaluation(evaluation);
            lastEvaluation = evaluation;
        }
    }

    void disposeInternal(Consumer<Throwable> failureSink) {
        if (isDisposed()) {
            return;
        }
        markDisposed();
        if (lastEvaluation != null) {
            lastEvaluation.runCleanups(failureSink);
        }
        detach();
    }

    @Override
    String describe() {
        return scope.path() + " effect #" + id();
    }

    @Override
    void disposeNode(Consumer<Throwable> failureSink) {
        disposeInternal(failureSink);
    }
}
