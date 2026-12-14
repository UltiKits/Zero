package com.ultikits.zero.api.runtime.signal.internal;

import com.ultikits.zero.api.runtime.Scheduler;
import com.ultikits.zero.api.runtime.signal.AsyncSignal;
import com.ultikits.zero.api.runtime.signal.AsyncValue;
import com.ultikits.zero.api.runtime.signal.Signal;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** An asynchronous signal backed by a state signal of {@link AsyncValue}. */
final class AsyncSignalImpl<T> implements AsyncSignal<T>, TrackedSignal {

    private final SignalScopeImpl scope;
    private final Scheduler scheduler;
    private final Supplier<T> loader;
    private final Signal<AsyncValue<T>> state;
    private final AtomicLong generation = new AtomicLong();
    private volatile boolean stopped;

    AsyncSignalImpl(SignalScopeImpl scope, Scheduler scheduler, Supplier<T> loader) {
        this.scope = scope;
        this.scheduler = scheduler;
        this.loader = loader;
        this.state = scope.state(AsyncValue.loading());
        scope.addCloseHook(this::stop, "async signal close hook");
    }

    @Override
    public AsyncValue<T> get() {
        return state.get();
    }

    @Override
    public AsyncValue<T> peek() {
        return state.peek();
    }

    @Override
    public GraphNode node() {
        return (GraphNode) state;
    }

    @Override
    public void refresh() {
        scope.checkGlobal("refresh an async signal");
        scope.checkOpen();
        if (stopped) {
            throw SignalErrors.disposed("the async signal");
        }
        start();
    }

    void start() {
        long token = generation.incrementAndGet();
        AsyncValue<T> current = state.peek();
        Optional<T> previous = current.previousValue();
        state.set(previous.isPresent() ? AsyncValue.loading(previous.get()) : AsyncValue.loading());
        try {
            scheduler.runAsync(() -> load(token));
        } catch (RuntimeException failure) {
            // The scheduler is closed; the owning scope is closing as well.
            stop();
        }
    }

    private void load(long token) {
        T value = null;
        Throwable failure = null;
        try {
            value = Objects.requireNonNull(loader.get(), "the async loader returned null");
        } catch (Throwable thrown) {
            failure = thrown;
        }
        T result = value;
        Throwable cause = failure;
        try {
            scheduler.sync(() -> deliver(token, result, cause));
        } catch (RuntimeException ignored) {
            // The scheduler is closed; a late result is irrelevant.
        }
    }

    private void deliver(long token, T value, Throwable failure) {
        if (stopped || token != generation.get() || scope.isClosed()) {
            return;
        }
        if (failure != null) {
            Optional<T> previous = state.peek().previousValue();
            state.set(
                    previous.isPresent()
                            ? AsyncValue.error(failure, previous.get())
                            : AsyncValue.error(failure));
            return;
        }
        state.set(AsyncValue.data(value));
    }

    private void stop() {
        stopped = true;
        generation.incrementAndGet();
    }
}
