package com.ultikits.zero.api.runtime.signal;

import java.util.Objects;
import java.util.Optional;

/**
 * The state of an {@link AsyncSignal}: a load is running, a value is available, or the last load
 * failed.
 *
 * <p>Every state carries the last successfully loaded value, if any, so a refresh can keep showing
 * the previous data while the new load runs. The state is immutable and safe to read from any
 * thread.
 *
 * @param <T> value type
 * @since 0.7.0
 */
public sealed interface AsyncValue<T> {

    /**
     * Returns whether a load is currently in flight.
     *
     * @return {@code true} for {@link Loading}
     */
    boolean isLoading();

    /**
     * Returns the loaded value, if this state carries one.
     *
     * @return the value for {@link Data}, empty otherwise
     */
    Optional<T> data();

    /**
     * Returns the failure, if this state carries one.
     *
     * @return the failure for {@link Error}, empty otherwise
     */
    Optional<Throwable> error();

    /**
     * Returns the last successfully loaded value carried by this state.
     *
     * @return the previous value, or empty when none is known
     */
    Optional<T> previousValue();

    /**
     * Returns the loaded or previous value, or the fallback when both are absent.
     *
     * @param fallback the value to return when no value is known
     * @return the best available value
     */
    T valueOrElse(T fallback);

    /**
     * Creates a loading state without a previous value.
     *
     * @param <T> the value type
     * @return a loading state
     */
    static <T> AsyncValue<T> loading() {
        return new Loading<>(Optional.empty());
    }

    /**
     * Creates a loading state that keeps a previous value for display.
     *
     * @param previous the last successfully loaded value
     * @param <T> the value type
     * @return a loading state carrying {@code previous}
     * @throws NullPointerException if {@code previous} is {@code null}
     */
    static <T> AsyncValue<T> loading(T previous) {
        return new Loading<>(Optional.of(Objects.requireNonNull(previous, "previous")));
    }

    /**
     * Creates a loaded state.
     *
     * @param value the loaded value
     * @param <T> the value type
     * @return a data state
     * @throws NullPointerException if {@code value} is {@code null}
     */
    static <T> AsyncValue<T> data(T value) {
        return new Data<>(Objects.requireNonNull(value, "value"));
    }

    /**
     * Creates a failed state without a previous value.
     *
     * @param cause the failure
     * @param <T> the value type
     * @return an error state
     * @throws NullPointerException if {@code cause} is {@code null}
     */
    static <T> AsyncValue<T> error(Throwable cause) {
        return new Error<>(Objects.requireNonNull(cause, "cause"), Optional.empty());
    }

    /**
     * Creates a failed state that keeps a previous value for display.
     *
     * @param cause the failure
     * @param previous the last successfully loaded value
     * @param <T> the value type
     * @return an error state carrying {@code previous}
     * @throws NullPointerException if an argument is {@code null}
     */
    static <T> AsyncValue<T> error(Throwable cause, T previous) {
        return new Error<>(
                Objects.requireNonNull(cause, "cause"),
                Optional.of(Objects.requireNonNull(previous, "previous")));
    }

    /**
     * A load is in flight.
     *
     * @param previous the last successfully loaded value, if any
     * @param <T> value type
     * @since 0.7.0
     */
    record Loading<T>(Optional<T> previous) implements AsyncValue<T> {

        public Loading {
            Objects.requireNonNull(previous, "previous");
        }

        @Override
        public boolean isLoading() {
            return true;
        }

        @Override
        public Optional<T> data() {
            return Optional.empty();
        }

        @Override
        public Optional<Throwable> error() {
            return Optional.empty();
        }

        @Override
        public Optional<T> previousValue() {
            return previous;
        }

        @Override
        public T valueOrElse(T fallback) {
            return previous.orElse(fallback);
        }
    }

    /**
     * A value was loaded.
     *
     * @param value the loaded value
     * @param <T> value type
     * @since 0.7.0
     */
    record Data<T>(T value) implements AsyncValue<T> {

        public Data {
            Objects.requireNonNull(value, "value");
        }

        @Override
        public boolean isLoading() {
            return false;
        }

        @Override
        public Optional<T> data() {
            return Optional.of(value);
        }

        @Override
        public Optional<Throwable> error() {
            return Optional.empty();
        }

        @Override
        public Optional<T> previousValue() {
            return Optional.of(value);
        }

        @Override
        public T valueOrElse(T fallback) {
            return value;
        }
    }

    /**
     * The last load failed.
     *
     * @param cause the failure
     * @param previous the last successfully loaded value, if any
     * @param <T> value type
     * @since 0.7.0
     */
    record Error<T>(Throwable cause, Optional<T> previous) implements AsyncValue<T> {

        public Error {
            Objects.requireNonNull(cause, "cause");
            Objects.requireNonNull(previous, "previous");
        }

        @Override
        public boolean isLoading() {
            return false;
        }

        @Override
        public Optional<T> data() {
            return Optional.empty();
        }

        @Override
        public Optional<Throwable> error() {
            return Optional.of(cause);
        }

        @Override
        public Optional<T> previousValue() {
            return previous;
        }

        @Override
        public T valueOrElse(T fallback) {
            return previous.orElse(fallback);
        }
    }
}
