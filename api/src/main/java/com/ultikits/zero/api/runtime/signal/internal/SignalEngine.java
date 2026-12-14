package com.ultikits.zero.api.runtime.signal.internal;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The single-threaded machinery shared by one scope tree: the evaluation stack, the dependency
 * invalidation queue, batching and effect dispatch.
 *
 * <p>One engine is created by the root scope and shared by every child scope. Sharing the stack is
 * what lets a child scope read an ancestor scope without ambient state; sharing the queue keeps a
 * write in one scope from dispatching half of its effects before the other half finishes.
 */
final class SignalEngine {

    private static final int MAX_EFFECT_ROUNDS = 100;

    private final BooleanSupplier globalThread;
    private final Consumer<Throwable> failureHandler;
    private final Deque<Evaluation> evaluations = new ArrayDeque<>();
    private final Set<EffectNode> pendingEffects = new LinkedHashSet<>();
    private final Deque<EffectNode> pendingQueue = new ArrayDeque<>();
    private int batchDepth;
    private boolean flushing;
    private boolean closed;

    SignalEngine(BooleanSupplier globalThread, Consumer<Throwable> failureHandler) {
        this.globalThread = Objects.requireNonNull(globalThread, "globalThread");
        this.failureHandler = Objects.requireNonNull(failureHandler, "failureHandler");
    }

    boolean isGlobalThread() {
        return globalThread.getAsBoolean();
    }

    void checkGlobal(String operation) {
        if (!isGlobalThread()) {
            throw SignalErrors.offThread(operation);
        }
    }

    boolean isEvaluating() {
        return !evaluations.isEmpty();
    }

    Evaluation currentEvaluation() {
        return evaluations.peek();
    }

    Evaluation beginEvaluation(GraphNode owner, boolean writable) {
        Evaluation evaluation = new Evaluation(owner.scope, owner, writable);
        evaluations.push(evaluation);
        return evaluation;
    }

    void endEvaluation(Evaluation evaluation) {
        if (evaluations.peek() != evaluation) {
            throw new IllegalStateException("the signal evaluation stack is unbalanced");
        }
        evaluations.pop();
        evaluation.commit();
    }

    boolean isOnStack(GraphNode node) {
        for (Evaluation evaluation : evaluations) {
            if (evaluation.owner() == node) {
                return true;
            }
        }
        return false;
    }

    void checkNoEvaluation(String operation) {
        if (!evaluations.isEmpty()) {
            throw SignalErrors.illegalOperation(
                    operation + " is not allowed during a signal evaluation");
        }
    }

    void checkWritable() {
        Evaluation evaluation = evaluations.peek();
        if (evaluation != null && !evaluation.writable()) {
            throw SignalErrors.illegalOperation("a computed value must not write signals");
        }
    }

    void checkOpen() {
        if (closed) {
            throw SignalErrors.closed();
        }
    }

    boolean isBusy() {
        return batchDepth > 0 || !evaluations.isEmpty() || flushing;
    }

    void batch(Runnable action) {
        Objects.requireNonNull(action, "action");
        batchDepth++;
        try {
            action.run();
        } finally {
            batchDepth--;
            if (batchDepth == 0) {
                maybeFlush();
            }
        }
    }

    void propagate(GraphNode origin) {
        Set<GraphNode> visited = new LinkedHashSet<>();
        Deque<GraphNode> queue = new ArrayDeque<>();
        queue.add(origin);
        while (!queue.isEmpty()) {
            GraphNode current = queue.poll();
            for (GraphNode dependent : current.dependents()) {
                if (dependent.isDisposed() || !visited.add(dependent)) {
                    continue;
                }
                dependent.invalidate();
                if (dependent instanceof EffectNode effect) {
                    enqueue(effect);
                } else {
                    queue.add(dependent);
                }
            }
        }
        maybeFlush();
    }

    void maybeFlush() {
        if (closed || flushing || batchDepth > 0 || !evaluations.isEmpty()) {
            return;
        }
        flush();
    }

    void reportFailure(Throwable failure) {
        try {
            failureHandler.accept(failure);
        } catch (RuntimeException ignored) {
            // A failing failure handler must not break the graph.
        }
    }

    void closeEngine() {
        closed = true;
        pendingEffects.clear();
        pendingQueue.clear();
    }

    private void enqueue(EffectNode effect) {
        if (effect.isDisposed()) {
            return;
        }
        if (pendingEffects.add(effect)) {
            pendingQueue.add(effect);
        }
    }

    private void flush() {
        flushing = true;
        try {
            int rounds = 0;
            while (!pendingQueue.isEmpty()) {
                if (++rounds > MAX_EFFECT_ROUNDS) {
                    pendingQueue.clear();
                    pendingEffects.clear();
                    reportFailure(SignalErrors.didNotSettle(MAX_EFFECT_ROUNDS));
                    return;
                }
                EffectNode effect = pendingQueue.poll();
                pendingEffects.remove(effect);
                if (effect.isDisposed()) {
                    continue;
                }
                try {
                    effect.runFromFlush();
                } catch (RuntimeException failure) {
                    reportFailure(SignalErrors.effectFailed(effect.describe(), failure));
                }
            }
        } finally {
            flushing = false;
        }
    }
}
