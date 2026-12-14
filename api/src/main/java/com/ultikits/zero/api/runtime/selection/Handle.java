package com.ultikits.zero.api.runtime.selection;

import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A live reference to at most one server object, resolved by an identifier.
 *
 * <p>Unlike {@link SingleSelection}, a handle does not freeze an object reference. Each call
 * resolves the identifier again, so a player who reconnects is visible through the same {@link
 * PlayerHandle}. Because resolution reads server state, all methods except identifier accessors
 * require the server global thread and throw a {@link
 * com.ultikits.zero.kernel.runtime.ZeroException} with {@code ZERO-5005} otherwise.
 *
 * <p>When the object does not currently exist the handle is <em>absent</em>: {@link #isPresent()}
 * returns {@code false}, {@link #toOptional()} is empty and {@link #ifPresent(Consumer)} does
 * nothing. Property accessors and actions on an absent handle throw {@link
 * java.util.NoSuchElementException}; check {@link #isPresent()} or use {@link #ifPresent(Consumer)}
 * when absence is expected. Obtaining an accessor object does not resolve the target and never
 * throws.
 *
 * <p>This interface is not intended to be implemented outside this library.
 *
 * @param <T> resolved object type
 * @since 0.6.0
 */
public interface Handle<T> {

    /**
     * Returns whether the object currently exists and can be resolved.
     *
     * @return {@code true} when the object is available
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if the call is
     *     not on the server global thread
     */
    boolean isPresent();

    /**
     * Resolves the current object.
     *
     * @return the current object, or an empty optional when it is absent
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if the call is
     *     not on the server global thread
     */
    Optional<T> toOptional();

    /**
     * Runs the action when the object is present.
     *
     * @param action action to run
     * @throws NullPointerException if {@code action} is {@code null}
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if the call is
     *     not on the server global thread
     */
    void ifPresent(Consumer<? super T> action);

    /**
     * Resolves the object and runs the action on the context that owns it: the server main thread
     * on Paper, or the entity's region thread on Folia. The action is queued for the next execution
     * point and never runs inline. If the object is removed after scheduling, the server retires
     * the task and the action is skipped.
     *
     * <p>Resolving the target reads server state, so this method requires the server global thread
     * and throws a {@link com.ultikits.zero.kernel.runtime.ZeroException} with {@code ZERO-5005}
     * otherwise. Folia region event handlers that already hold the live player or entity should use
     * {@code zero.executors().entity(entity)} instead of this handle method.
     *
     * @param action the action to run on the owning context
     * @return a handle that cancels the queued work
     * @throws NullPointerException if {@code action} is {@code null}
     * @throws java.util.NoSuchElementException if the object is absent
     * @throws com.ultikits.zero.kernel.runtime.ZeroException with {@code ZERO-5005} if the call is
     *     not on the server global thread
     * @since 0.9.0
     */
    TaskHandle execute(Runnable action);
}
