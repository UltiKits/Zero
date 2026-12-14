package com.ultikits.zero.api.runtime.selection.internal;

import com.ultikits.zero.api.runtime.selection.SingleSelection;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Fixed zero-or-one selection backed by an immutable list. */
final class SingleSelectionImpl<T> implements SingleSelection<T> {

    private final List<T> base;
    private final SelectionStages<T> stages;

    private SingleSelectionImpl(List<T> base, SelectionStages<T> stages) {
        this.base = base;
        this.stages = stages;
    }

    /**
     * Creates a fixed single selection from an optional value.
     *
     * @param value the captured element, or empty
     * @param <T> element type
     * @return a single selection
     */
    static <T> SingleSelection<T> of(Optional<T> value) {
        Objects.requireNonNull(value, "value");
        if (value.isEmpty()) {
            return EmptySelection.instance();
        }
        return new SingleSelectionImpl<>(List.of(value.get()), SelectionStages.empty());
    }

    @Override
    public boolean isPresent() {
        return stages.apply(base).findAny().isPresent();
    }

    @Override
    public T get() {
        return stages.apply(base).findFirst().orElseThrow(SingleSelectionImpl::emptyFailure);
    }

    @Override
    public T orElse(T fallback) {
        return stages.apply(base).findFirst().orElse(fallback);
    }

    @Override
    public T orElseThrow() {
        return get();
    }

    @Override
    public Optional<T> toOptional() {
        return stages.apply(base).findFirst();
    }

    @Override
    public void ifPresent(Consumer<? super T> action) {
        Objects.requireNonNull(action, "action");
        stages.apply(base).findFirst().ifPresent(action);
    }

    @Override
    public SingleSelection<T> filter(Predicate<? super T> predicate) {
        return new SingleSelectionImpl<>(base, stages.filter(predicate));
    }

    @Override
    public SingleSelection<T> limit(int count) {
        return new SingleSelectionImpl<>(base, stages.limit(count));
    }

    @Override
    public SingleSelection<T> first() {
        return this;
    }

    @Override
    public SingleSelection<T> snapshot() {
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

    private static NoSuchElementException emptyFailure() {
        return new NoSuchElementException("Selection is empty");
    }

    @Override
    public String toString() {
        return "SingleSelection";
    }
}
