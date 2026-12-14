package com.ultikits.zero.api.runtime.selection.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Immutable, ordered filter/limit stages shared by the selection implementations.
 *
 * <p>Evaluation is a single stream pass, so {@code exists} stops at the first match and an
 * exhausted limit stops scanning immediately.
 */
final class SelectionStages<T> {

    private static final SelectionStages<?> EMPTY = new SelectionStages<>(List.of());

    private final List<Function<Stream<T>, Stream<T>>> stages;

    private SelectionStages(List<Function<Stream<T>, Stream<T>>> stages) {
        this.stages = List.copyOf(stages);
    }

    @SuppressWarnings("unchecked")
    static <T> SelectionStages<T> empty() {
        return (SelectionStages<T>) EMPTY;
    }

    SelectionStages<T> filter(Predicate<? super T> predicate) {
        Objects.requireNonNull(predicate, "predicate");
        return append(stream -> stream.filter(predicate));
    }

    SelectionStages<T> limit(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("count must not be negative: " + count);
        }
        return append(stream -> stream.limit(count));
    }

    Stream<T> apply(List<T> base) {
        Stream<T> stream = base.stream();
        for (Function<Stream<T>, Stream<T>> stage : stages) {
            stream = stage.apply(stream);
        }
        return stream;
    }

    List<T> collect(List<T> base) {
        return List.copyOf(apply(base).toList());
    }

    private SelectionStages<T> append(Function<Stream<T>, Stream<T>> stage) {
        List<Function<Stream<T>, Stream<T>>> next = new ArrayList<>(stages.size() + 1);
        next.addAll(stages);
        next.add(stage);
        return new SelectionStages<>(next);
    }
}
