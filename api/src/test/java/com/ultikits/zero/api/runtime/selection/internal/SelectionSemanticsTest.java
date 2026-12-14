package com.ultikits.zero.api.runtime.selection.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.api.runtime.selection.LiveSelection;
import com.ultikits.zero.api.runtime.selection.Selection;
import com.ultikits.zero.api.runtime.selection.SingleSelection;
import com.ultikits.zero.api.runtime.selection.SnapshotSelection;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** The pipeline algebra, live/snapshot/single/empty semantics and argument validation. */
class SelectionSemanticsTest {

    private static SnapshotSelection<Integer> selection(Integer... values) {
        return new SnapshotSelectionImpl<>(List.of(values));
    }

    @Test
    void filterAndLimitApplyInCallOrder() {
        assertThat(selection(1, 2, 3, 4, 5).limit(2).filter(value -> value > 1).toList())
                .containsExactly(2);
        assertThat(selection(1, 2, 3, 4, 5).filter(value -> value > 1).limit(2).toList())
                .containsExactly(2, 3);
    }

    @Test
    void repeatedLimitsKeepTheSmallestBound() {
        assertThat(selection(1, 2, 3, 4, 5).limit(3).limit(2).toList()).containsExactly(1, 2);
        assertThat(selection(1, 2, 3, 4, 5).limit(2).limit(3).toList()).containsExactly(1, 2);
    }

    @Test
    void limitZeroProducesAnEmptyResultAndPreservesTheFlavour() {
        SnapshotSelection<Integer> limited = selection(1, 2, 3).limit(0);

        assertThat(limited.toList()).isEmpty();
        assertThat(limited.count()).isZero();
        assertThat(limited.exists()).isFalse();
        assertThat(limited).isInstanceOf(SnapshotSelection.class);
    }

    @Test
    void nullAndNegativeArgumentsAreRejected() {
        assertThatThrownBy(() -> selection(1).filter(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("predicate");
        assertThatThrownBy(() -> selection(1).limit(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("count");
        assertThatThrownBy(() -> selection(1).forEach(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("action");
    }

    @Test
    void terminalOperationsSeeTheSamePipeline() {
        SnapshotSelection<Integer> pipeline =
                selection(1, 2, 3, 4).filter(value -> value % 2 == 0).limit(1);

        List<Integer> visited = new ArrayList<>();
        pipeline.forEach(visited::add);

        assertThat(pipeline.count()).isEqualTo(1);
        assertThat(pipeline.exists()).isTrue();
        assertThat(pipeline.toList()).containsExactly(2);
        assertThat(visited).containsExactly(2);
    }

    @Test
    void existsAndFirstStopAtTheFirstMatch() {
        AtomicInteger evaluations = new AtomicInteger();
        SnapshotSelection<Integer> pipeline =
                selection(1, 2, 3, 4)
                        .filter(
                                value -> {
                                    evaluations.incrementAndGet();
                                    return value == 2;
                                });

        assertThat(pipeline.exists()).isTrue();
        assertThat(evaluations).hasValue(2);

        evaluations.set(0);
        assertThat(pipeline.first().isPresent()).isTrue();
        assertThat(evaluations).hasValue(2);
    }

    @Test
    void forEachStopsAfterReachingTheLimit() {
        List<Integer> visited = new ArrayList<>();

        selection(1, 2, 3, 4).limit(2).forEach(visited::add);

        assertThat(visited).containsExactly(1, 2);
    }

    @Test
    void predicateAndConsumerFailuresPropagate() {
        assertThatThrownBy(
                        () ->
                                selection(1)
                                        .filter(
                                                value -> {
                                                    throw new IllegalStateException("failed");
                                                })
                                        .toList())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("failed");

        assertThatThrownBy(
                        () ->
                                selection(1)
                                        .forEach(
                                                value -> {
                                                    throw new IllegalArgumentException("failed");
                                                }))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("failed");
    }

    @Test
    void toListIsImmutable() {
        List<Integer> values = selection(1, 2).toList();

        assertThatThrownBy(() -> values.add(3)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void liveSelectionReQueriesAndSeesLaterElements() {
        List<Integer> source = new ArrayList<>(List.of(1, 2));
        LiveSelection<Integer> live = new LiveSelectionImpl<>(() -> List.copyOf(source), () -> {});

        assertThat(live.toList()).containsExactly(1, 2);

        source.add(3);

        assertThat(live.toList()).containsExactly(1, 2, 3);
        assertThat(live.count()).isEqualTo(3);
        assertThat(live.exists()).isTrue();
    }

    @Test
    void liveSelectionRunsTheGuardForEveryTerminalOperation() {
        AtomicBoolean offThread = new AtomicBoolean();
        LiveSelection<Integer> live =
                new LiveSelectionImpl<>(
                        () -> List.of(1),
                        () -> {
                            if (offThread.get()) {
                                throw new IllegalStateException("off thread");
                            }
                        });

        assertThatCode(() -> live.filter(value -> true).limit(1)).doesNotThrowAnyException();

        offThread.set(true);
        assertThatThrownBy(live::toList).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(live::count).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(live::exists).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> live.forEach(value -> {}))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(live::snapshot).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(live::first).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void firstFreezesTheCurrentFirstElementOfTheWholePipeline() {
        List<Integer> source = new ArrayList<>(List.of(1, 2, 3));
        LiveSelection<Integer> live = new LiveSelectionImpl<>(() -> List.copyOf(source), () -> {});

        SingleSelection<Integer> first = live.filter(value -> value > 1).first();
        source.clear();

        assertThat(first.get()).isEqualTo(2);
        assertThat(live.exists()).isFalse();
    }

    @Test
    void snapshotFreezesTheCurrentResult() {
        List<Integer> source = new ArrayList<>(List.of(1, 2));
        LiveSelection<Integer> live = new LiveSelectionImpl<>(() -> List.copyOf(source), () -> {});

        SnapshotSelection<Integer> snapshot = live.snapshot();
        source.add(3);

        assertThat(snapshot.toList()).containsExactly(1, 2);
        assertThat(snapshot.snapshot()).isSameAs(snapshot);
        assertThat(live.toList()).containsExactly(1, 2, 3);
    }

    @Test
    void snapshotAndSingleSelectionsNeverUseTheGuard() {
        AtomicBoolean offThread = new AtomicBoolean();
        LiveSelection<Integer> live =
                new LiveSelectionImpl<>(
                        () -> List.of(1),
                        () -> {
                            if (offThread.get()) {
                                throw new IllegalStateException("off thread");
                            }
                        });
        SnapshotSelection<Integer> snapshot = live.snapshot();
        SingleSelection<Integer> single = snapshot.first();

        offThread.set(true);

        assertThatCode(
                        () -> {
                            snapshot.toList();
                            snapshot.count();
                            snapshot.exists();
                            snapshot.forEach(value -> {});
                            snapshot.first();
                            single.isPresent();
                            single.get();
                            single.toOptional();
                            single.ifPresent(value -> {});
                        })
                .doesNotThrowAnyException();
    }

    @Test
    void singleSelectionExposesOneElement() {
        SingleSelection<Integer> present = SingleSelectionImpl.of(java.util.Optional.of(7));
        SingleSelection<Integer> empty = SingleSelectionImpl.of(java.util.Optional.empty());

        assertThat(present.isPresent()).isTrue();
        assertThat(present.get()).isEqualTo(7);
        assertThat(present.orElse(1)).isEqualTo(7);
        assertThat(present.orElseThrow()).isEqualTo(7);
        assertThat(present.toOptional()).contains(7);
        assertThat(present.toList()).containsExactly(7);
        assertThat(present.count()).isEqualTo(1);
        assertThat(present.first()).isSameAs(present);
        assertThat(present.snapshot()).isSameAs(present);

        assertThat(empty.isPresent()).isFalse();
        assertThat(empty.orElse(1)).isEqualTo(1);
        assertThat(empty.toOptional()).isEmpty();
        assertThatThrownBy(empty::get).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(empty::orElseThrow).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void singleSelectionFilterAndLimitStaySingle() {
        SingleSelection<Integer> present = SingleSelectionImpl.of(java.util.Optional.of(7));

        assertThat(present.filter(value -> value > 10).isPresent()).isFalse();
        assertThat(present.filter(value -> value > 10)).isInstanceOf(SingleSelection.class);
        assertThat(present.limit(0).isPresent()).isFalse();
        assertThat(present.limit(1).isPresent()).isTrue();
        assertThatThrownBy(() -> present.limit(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void emptySelectionIsSharedAndThreadFree() {
        Selection<Integer> empty = Selection.empty();

        assertThat(empty).isSameAs(Selection.empty());
        assertThat(empty.first()).isSameAs(empty);
        assertThat(empty.snapshot()).isSameAs(empty);
        assertThat(empty.filter(value -> true)).isSameAs(empty);
        assertThat(empty.limit(0)).isSameAs(empty);
        assertThat(empty.toList()).isEmpty();
        assertThat(empty.count()).isZero();
        assertThat(empty.exists()).isFalse();
        assertThatThrownBy(EmptySelection.<Integer>instance()::orElseThrow)
                .isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> empty.filter(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("predicate");
        assertThatThrownBy(() -> empty.limit(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("count");
        assertThatCode(() -> empty.forEach(value -> {})).doesNotThrowAnyException();
    }

    @Test
    void liveSelectionRejectsNullQueryAndGuard() {
        Supplier<List<Integer>> query = () -> List.of(1);

        assertThatThrownBy(() -> new LiveSelectionImpl<>(null, () -> {}))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("query");
        assertThatThrownBy(() -> new LiveSelectionImpl<>(query, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("guard");
    }
}
