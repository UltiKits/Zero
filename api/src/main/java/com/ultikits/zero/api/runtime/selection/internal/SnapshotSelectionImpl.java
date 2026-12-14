package com.ultikits.zero.api.runtime.selection.internal;

import com.ultikits.zero.api.runtime.selection.SingleSelection;
import com.ultikits.zero.api.runtime.selection.SnapshotSelection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Snapshot selection over an immutable captured list. */
final class SnapshotSelectionImpl<T> implements SnapshotSelection<T> {

    private final List<T> base;
    private final SelectionStages<T> stages;

    SnapshotSelectionImpl(List<T> base) {
        this(List.copyOf(Objects.requireNonNull(base, "base")), SelectionStages.empty());
    }

    private SnapshotSelectionImpl(List<T> base, SelectionStages<T> stages) {
        this.base = base;
        this.stages = stages;
    }

    @Override
    public SnapshotSelection<T> filter(Predicate<? super T> predicate) {
        return new SnapshotSelectionImpl<>(base, stages.filter(predicate));
    }

    @Override
    public SnapshotSelection<T> limit(int count) {
        return new SnapshotSelectionImpl<>(base, stages.limit(count));
    }

    @Override
    public SingleSelection<T> first() {
        return SingleSelectionImpl.of(stages.apply(base).findFirst());
    }

    @Override
    public SnapshotSelection<T> snapshot() {
        return this;
    }

    @Override
    public void forEach(Consumer<? super T> action) {
        Objects.requireNonNull(action, "action");
        stages.apply(base).forEachOrdered(action);
    }

    @Override
    public List<T> toList() {
        return stages.collect(base);
    }

    @Override
    public int count() {
        return (int) stages.apply(base).count();
    }

    @Override
    public boolean exists() {
        return stages.apply(base).findAny().isPresent();
    }

    @Override
    public String toString() {
        return "SnapshotSelection";
    }
}
