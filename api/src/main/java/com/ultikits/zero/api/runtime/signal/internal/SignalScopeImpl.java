package com.ultikits.zero.api.runtime.signal.internal;

import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.signal.AsyncSignal;
import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Ref;
import com.ultikits.zero.api.runtime.signal.Signal;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.api.runtime.signal.SignalScope.Failure;
import com.ultikits.zero.api.runtime.signal.Subscription;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A scope in the signal tree. It owns its nodes and its lifetime; the evaluation machinery,
 * batching and effect dispatch live in the {@link SignalEngine} shared with the parent scope.
 *
 * <p>A child scope may read a state or computed value of an ancestor scope. The reverse direction
 * is rejected: the parent would outlive the child and could keep a dangling dependency. Sibling
 * scopes are independent.
 */
public final class SignalScopeImpl implements SignalScope {

    private final SignalEngine engine;
    private final SignalScopeImpl parent;
    private final String name;
    private final List<SignalScopeImpl> children = new ArrayList<>();
    private final List<GraphNode> nodes = new ArrayList<>();
    private final List<CloseHook> closeHooks = new ArrayList<>();
    private long sequence;
    private volatile boolean closed;

    public SignalScopeImpl(BooleanSupplier isGlobalThread, Consumer<Throwable> failureHandler) {
        this.engine = new SignalEngine(isGlobalThread, failureHandler);
        this.parent = null;
        this.name = "root";
    }

    private SignalScopeImpl(SignalScopeImpl parent, String name) {
        this.engine = parent.engine;
        this.parent = parent;
        this.name = name;
    }

    @Override
    public <T> Signal<T> state(T initial) {
        return state(initial, (left, right) -> Objects.equals(left, right));
    }

    @Override
    public <T> Signal<T> state(T initial, BiPredicate<T, T> equality) {
        Objects.requireNonNull(initial, "initial");
        Objects.requireNonNull(equality, "equality");
        checkWritableContext("create a state signal");
        StateNode<T> node = new StateNode<>(this, nextId(), initial, equality);
        nodes.add(node);
        return node;
    }

    @Override
    public <T> ReadOnlySignal<T> computed(Function<Ref, T> computation) {
        Objects.requireNonNull(computation, "computation");
        checkWritableContext("create a computed signal");
        ComputedNode<T> node = new ComputedNode<>(this, nextId(), computation);
        nodes.add(node);
        return node;
    }

    @Override
    public Subscription effect(Consumer<Ref> body) {
        Objects.requireNonNull(body, "body");
        checkWritableContext("create an effect");
        EffectNode node = new EffectNode(this, nextId(), body);
        nodes.add(node);
        try {
            node.runFirst();
        } catch (RuntimeException failure) {
            node.disposeInternal(
                    cleanup -> reportFailure(SignalErrors.effectFailed(node.describe(), cleanup)));
            engine.maybeFlush();
            throw SignalErrors.effectFailed(node.describe(), failure);
        } catch (Error failure) {
            node.disposeInternal(
                    cleanup -> reportFailure(SignalErrors.effectFailed(node.describe(), cleanup)));
            engine.maybeFlush();
            throw failure;
        }
        engine.maybeFlush();
        return node;
    }

    @Override
    public <T> AsyncSignal<T> async(Scheduler scheduler, Supplier<T> loader) {
        Objects.requireNonNull(scheduler, "scheduler");
        Objects.requireNonNull(loader, "loader");
        checkWritableContext("create an async signal");
        AsyncSignalImpl<T> signal = new AsyncSignalImpl<>(this, scheduler, loader);
        signal.start();
        return signal;
    }

    @Override
    public SignalScope fork() {
        return fork("#" + nextId());
    }

    @Override
    public SignalScope fork(String name) {
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) {
            throw new IllegalArgumentException("a child scope name must not be blank");
        }
        checkWritableContext("fork a signal scope");
        SignalScopeImpl child = new SignalScopeImpl(this, name.trim());
        children.add(child);
        return child;
    }

    String path() {
        return parent == null ? name : parent.path() + "/" + name;
    }

    @Override
    public void batch(Runnable action) {
        Objects.requireNonNull(action, "action");
        checkWritableContext("run a batch");
        engine.batch(action);
    }

    @Override
    public Subscription onClose(Runnable action) {
        Objects.requireNonNull(action, "action");
        checkWritableContext("register a close callback");
        CloseHook hook = new CloseHook(this, action, "close callback #" + nextId());
        closeHooks.add(hook);
        return hook;
    }

    @Override
    public List<Failure> closeWithFailures() {
        engine.checkGlobal("close a signal scope");
        if (closed) {
            return List.of();
        }
        if (engine.isBusy()) {
            throw SignalErrors.illegalOperation(
                    "a signal scope cannot close during an evaluation, a batch or effect dispatch");
        }
        closed = true;
        List<Failure> failures = new ArrayList<>();
        for (SignalScopeImpl child : List.copyOf(children)) {
            failures.addAll(child.closeWithFailures());
        }
        children.clear();
        for (int index = nodes.size() - 1; index >= 0; index--) {
            GraphNode node = nodes.get(index);
            node.disposeNode(failure -> recordFailure(failures, node.describe(), failure));
        }
        nodes.clear();
        for (int index = closeHooks.size() - 1; index >= 0; index--) {
            CloseHook hook = closeHooks.get(index);
            if (hook.isDisposed()) {
                continue;
            }
            hook.markRun();
            try {
                hook.action().run();
            } catch (RuntimeException | Error failure) {
                recordFailure(failures, hook.description(), failure);
            }
        }
        closeHooks.clear();
        if (parent == null) {
            engine.closeEngine();
        } else {
            parent.children.remove(this);
        }
        return List.copyOf(failures);
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    SignalEngine engine() {
        return engine;
    }

    boolean isAncestorOrSelf(SignalScopeImpl other) {
        for (SignalScopeImpl current = other; current != null; current = current.parent) {
            if (current == this) {
                return true;
            }
        }
        return false;
    }

    boolean isGlobalThread() {
        return engine.isGlobalThread();
    }

    boolean isEvaluating() {
        return engine.isEvaluating();
    }

    Evaluation currentEvaluation() {
        return engine.currentEvaluation();
    }

    Evaluation beginEvaluation(GraphNode owner, boolean writable) {
        return engine.beginEvaluation(owner, writable);
    }

    void endEvaluation(Evaluation evaluation) {
        engine.endEvaluation(evaluation);
    }

    boolean isOnStack(GraphNode node) {
        return engine.isOnStack(node);
    }

    void checkGlobal(String operation) {
        engine.checkGlobal(operation);
    }

    void checkOpen() {
        if (closed) {
            throw SignalErrors.closed();
        }
        engine.checkOpen();
    }

    void checkNoEvaluation(String operation) {
        engine.checkNoEvaluation(operation);
    }

    void checkWritable() {
        engine.checkWritable();
    }

    void propagate(GraphNode origin) {
        engine.propagate(origin);
    }

    void maybeFlush() {
        engine.maybeFlush();
    }

    void reportFailure(Throwable failure) {
        engine.reportFailure(failure);
    }

    void disposeHook(CloseHook hook) {
        checkGlobal("dispose a close callback");
        checkOpen();
        checkNoEvaluation("dispose a close callback");
        if (hook.isDisposed()) {
            return;
        }
        hook.markRun();
        closeHooks.remove(hook);
    }

    CloseHook addCloseHook(Runnable action, String description) {
        CloseHook hook = new CloseHook(this, action, description);
        closeHooks.add(hook);
        return hook;
    }

    private void checkWritableContext(String operation) {
        checkGlobal(operation);
        checkOpen();
        checkNoEvaluation(operation);
    }

    private void recordFailure(List<Failure> failures, String location, Throwable cause) {
        failures.add(new Failure(location, cause));
        engine.reportFailure(SignalErrors.disposeFailed(location, cause));
    }

    private long nextId() {
        return sequence++;
    }
}
