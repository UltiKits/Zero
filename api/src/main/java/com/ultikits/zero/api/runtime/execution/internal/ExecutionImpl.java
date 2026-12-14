package com.ultikits.zero.api.runtime.execution.internal;

import com.ultikits.zero.api.runtime.execution.Execution;
import com.ultikits.zero.api.runtime.execution.ExecutionService;
import com.ultikits.zero.api.runtime.execution.Executor;
import com.ultikits.zero.api.runtime.selection.Handle;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import org.bukkit.entity.Entity;

/**
 * The platform-neutral {@link Execution} implementation: a {@link CompletableFuture} plus
 * context-bound callback dispatch. Keep this class free of server calls so the api module can test
 * the chain without Paper.
 *
 * <p>Implementation package. It is public so the Bukkit execution service can construct it; it is
 * not part of the public contract.
 */
public final class ExecutionImpl<T> implements Execution<T> {

    private final ExecutionService service;
    private final Executor origin;
    private final CompletableFuture<T> future;
    private final TaskHandle handle;
    private final Consumer<Throwable> reporter;

    /**
     * Creates one pending execution.
     *
     * @param service the owning execution service
     * @param origin the context that produces the value
     * @param upstream the upstream task handle
     * @param future the completion state
     * @param reporter the failure reporter, normally the plugin logger
     */
    public ExecutionImpl(
            ExecutionService service,
            Executor origin,
            TaskHandle upstream,
            CompletableFuture<T> future,
            Consumer<Throwable> reporter) {
        this.service = Objects.requireNonNull(service, "service");
        this.origin = Objects.requireNonNull(origin, "origin");
        this.future = Objects.requireNonNull(future, "future");
        this.reporter = Objects.requireNonNull(reporter, "reporter");
        TaskHandle required = Objects.requireNonNull(upstream, "upstream");
        this.handle =
                new TaskHandle() {
                    @Override
                    public void cancel() {
                        try {
                            required.cancel();
                        } finally {
                            future.cancel(false);
                        }
                    }

                    @Override
                    public boolean isCancelled() {
                        return required.isCancelled() || future.isCancelled();
                    }
                };
    }

    @Override
    public TaskHandle handle() {
        return handle;
    }

    @Override
    public boolean isDone() {
        return future.isDone();
    }

    @Override
    public Execution<T> then(Consumer<? super T> action) {
        Objects.requireNonNull(action, "action");
        future.whenComplete(
                (value, failure) -> {
                    if (failure == null) {
                        dispatch(origin, () -> action.accept(value));
                    }
                });
        return this;
    }

    @Override
    public Execution<T> thenOn(Executor target, Consumer<? super T> action) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(action, "action");
        future.whenComplete(
                (value, failure) -> {
                    if (failure == null) {
                        dispatch(target, () -> action.accept(value));
                    }
                });
        return this;
    }

    @Override
    public Execution<T> thenOn(Entity target, Consumer<? super T> action) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(action, "action");
        future.whenComplete(
                (value, failure) -> {
                    if (failure != null) {
                        return;
                    }
                    try {
                        dispatch(service.entity(target), () -> action.accept(value));
                    } catch (RuntimeException schedulingFailure) {
                        report(schedulingFailure);
                    }
                });
        return this;
    }

    @Override
    public Execution<T> thenOn(Handle<?> target, Consumer<? super T> action) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(action, "action");
        future.whenComplete(
                (value, failure) -> {
                    if (failure != null) {
                        return;
                    }
                    try {
                        dispatch(
                                service.global(),
                                () -> {
                                    try {
                                        target.execute(() -> action.accept(value));
                                    } catch (NoSuchElementException absent) {
                                        // The target went away before delivery; nothing to do.
                                    } catch (RuntimeException schedulingFailure) {
                                        report(schedulingFailure);
                                    }
                                });
                    } catch (RuntimeException schedulingFailure) {
                        report(schedulingFailure);
                    }
                });
        return this;
    }

    @Override
    public Execution<T> onError(Consumer<? super Throwable> action) {
        Objects.requireNonNull(action, "action");
        future.whenComplete(
                (value, failure) -> {
                    if (failure != null) {
                        Throwable cause = unwrap(failure);
                        dispatch(origin, () -> action.accept(cause));
                    }
                });
        return this;
    }

    private void dispatch(Executor target, Runnable action) {
        try {
            target.execute(
                    () -> {
                        try {
                            action.run();
                        } catch (RuntimeException callbackFailure) {
                            report(callbackFailure);
                        }
                    });
        } catch (RuntimeException schedulingFailure) {
            report(schedulingFailure);
        }
    }

    private void report(Throwable failure) {
        try {
            reporter.accept(failure);
        } catch (RuntimeException ignored) {
            // A broken reporter must not break the completion thread.
        }
    }

    private static Throwable unwrap(Throwable failure) {
        if (failure instanceof CompletionException && failure.getCause() != null) {
            return failure.getCause();
        }
        return failure;
    }

    @Override
    public String toString() {
        return "Execution[" + origin.description() + ", done=" + future.isDone() + "]";
    }
}
