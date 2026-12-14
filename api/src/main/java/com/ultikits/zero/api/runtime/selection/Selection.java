package com.ultikits.zero.api.runtime.selection;

import com.ultikits.zero.api.runtime.selection.internal.EmptySelection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * A lazily evaluated group of server objects with a uniform set of terminal operations.
 *
 * <p>Operations are split into two groups: {@link #filter(Predicate)}, {@link #limit(int)}, {@link
 * #first()} and {@link #snapshot()} describe or freeze a selection; {@link #forEach(Consumer)},
 * {@link #toList()}, {@link #count()} and {@link #exists()} execute it.
 *
 * <p><b>Order matters.</b> {@code filter} and {@code limit} stages are applied in call order:
 *
 * <pre>{@code
 * // Takes the first five online players, then keeps the VIPs among them.
 * selection.onlinePlayers().limit(5).filter(player -> player.hasPermission("vip")).toList();
 *
 * // Keeps all VIPs, then takes the first five.
 * selection.onlinePlayers().filter(player -> player.hasPermission("vip")).limit(5).toList();
 * }</pre>
 *
 * <p><b>Live selections re-query on every terminal operation.</b> A live selection is returned by
 * {@link SelectionService}; call {@link #snapshot()} to freeze the current result set, or {@link
 * #first()} to freeze a single element. The result order of each query is documented on the factory
 * that creates it.
 *
 * <p><b>Threading.</b> Terminal operations on a live selection query the server and therefore must
 * run on the server global thread; they throw a {@link
 * com.ultikits.zero.kernel.runtime.ZeroException} with {@code ZERO-5005} otherwise. Snapshot and
 * single selections only read an already captured result set and may be consumed from any thread;
 * this interface's own methods never query because it has no live flavour.
 *
 * <p>Required arguments reject {@code null} with a {@link NullPointerException} naming the
 * parameter. A negative {@code limit} is rejected with {@link IllegalArgumentException}. Exceptions
 * thrown by predicates and consumers propagate to the caller unchanged; partially applied side
 * effects are not rolled back.
 *
 * <p>This interface is not intended to be implemented outside this library.
 *
 * @param <T> element type
 * @since 0.6.0
 */
public interface Selection<T> {

    /**
     * Appends a filter stage. The predicate is evaluated on each execution, so a live selection
     * re-evaluates it after the server state changes.
     *
     * @param predicate filter predicate
     * @return a new selection with this stage appended
     * @throws NullPointerException if {@code predicate} is {@code null}
     */
    Selection<T> filter(Predicate<? super T> predicate);

    /**
     * Appends a limit stage. The stage applies to the elements that reach it, in the current
     * pipeline order.
     *
     * @param count maximum number of elements to pass this stage; zero is allowed
     * @return a new selection with this stage appended
     * @throws IllegalArgumentException if {@code count} is negative
     */
    Selection<T> limit(int count);

    /**
     * Freezes the first element of the current query result, or an empty single selection when the
     * result is empty.
     *
     * <p>For a live selection this queries immediately and therefore requires the server global
     * thread. For a snapshot selection it reads the already captured result and may be called from
     * any thread. The returned single selection is always fixed: later server changes do not change
     * its presence or element reference.
     *
     * @return a fixed single selection containing zero or one element
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if this is a
     *     live selection and the call is not on the server global thread
     */
    SingleSelection<T> first();

    /**
     * Freezes the current query result.
     *
     * <p>For a live selection this queries immediately and therefore requires the server global
     * thread. For a snapshot selection this returns the same snapshot. Later server changes do not
     * change the captured membership; the element objects themselves may still change state.
     *
     * @return a snapshot selection with the current result set
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if this is a
     *     live selection and the call is not on the server global thread
     */
    Selection<T> snapshot();

    /**
     * Runs the action for every element produced by the current pipeline, in query order.
     *
     * @param action action to run
     * @throws NullPointerException if {@code action} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if this is a
     *     live selection and the call is not on the server global thread
     */
    void forEach(Consumer<? super T> action);

    /**
     * Materializes the current pipeline into an immutable list.
     *
     * @return an immutable list in query order
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if this is a
     *     live selection and the call is not on the server global thread
     */
    List<T> toList();

    /**
     * Counts the elements produced by the current pipeline.
     *
     * @return element count, never negative
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if this is a
     *     live selection and the call is not on the server global thread
     */
    int count();

    /**
     * Returns whether the current pipeline produces at least one element. Implementations stop as
     * soon as a matching element is found.
     *
     * @return {@code true} when at least one element matches
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if this is a
     *     live selection and the call is not on the server global thread
     */
    boolean exists();

    /**
     * Returns the shared empty selection. Its operations are no-ops that produce empty results and
     * it may be used from any thread.
     *
     * @param <T> element type
     * @return an empty selection
     */
    static <T> Selection<T> empty() {
        return EmptySelection.empty();
    }
}
