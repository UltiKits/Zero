package com.ultikits.zero.api.runtime.selection.internal;

import com.ultikits.zero.api.runtime.selection.LiveSelection;
import com.ultikits.zero.api.runtime.selection.SingleSelection;
import com.ultikits.zero.api.runtime.selection.SnapshotSelection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Live selection backed by a query supplier that is re-run for every terminal operation.
 *
 * <p>Implementation package. It is public so the platform adapter can construct it; it is not part
 * of the public contract.
 */
public final class LiveSelectionImpl<T> implements LiveSelection<T> {

    private final Supplier<List<T>> query;
    private final Runnable guard;
    private final SelectionStages<T> stages;

    /**
     * Creates a live selection.
     *
     * @param query supplier of the current server result; called after the guard passes
     * @param guard pre-execution check that throws when the caller is off the server global thread
     */
    public LiveSelectionImpl(Supplier<List<T>> query, Runnable guard) {
        this(query, guard, SelectionStages.empty());
    }

    private LiveSelectionImpl(Supplier<List<T>> query, Runnable guard, SelectionStages<T> stages) {
        this.query = Objects.requireNonNull(query, "query");
        this.guard = Objects.requireNonNull(guard, "guard");
        this.stages = stages;
    }

    @Override
    public LiveSelection<T> filter(Predicate<? super T> predicate) {
        return new LiveSelectionImpl<>(query, guard, stages.filter(predicate));
    }

    @Override
    public LiveSelection<T> limit(int count) {
        return new LiveSelectionImpl<>(query, guard, stages.limit(count));
    }

    @Override
    public SingleSelection<T> first() {
        guard.run();
        return SingleSelectionImpl.of(stages.apply(query.get()).findFirst());
    }

    @Override
    public SnapshotSelection<T> snapshot() {
        guard.run();
        return new SnapshotSelectionImpl<>(stages.collect(query.get()));
    }

    @Override
    public void forEach(Consumer<? super T> action) {
        Objects.requireNonNull(action, "action");
        guard.run();
        stages.apply(query.get()).forEachOrdered(action);
    }

    @Override
    public List<T> toList() {
        guard.run();
        return stages.collect(query.get());
    }

    @Override
    public int count() {
        guard.run();
        return (int) stages.apply(query.get()).count();
    }

    @Override
    public boolean exists() {
        guard.run();
        return stages.apply(query.get()).findAny().isPresent();
    }

    @Override
    public String toString() {
        return "LiveSelection";
    }
}
