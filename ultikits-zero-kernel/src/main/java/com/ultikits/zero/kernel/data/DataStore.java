package com.ultikits.zero.kernel.data;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A directory of typed tables with in-memory indexes and durable JSON storage.
 *
 * <p>The store is created by the composition root and exposed through {@code Zero.data(Class)}.
 * Tables open lazily on the first repository access. Writes are applied to the in-memory table
 * immediately and persisted asynchronously by a single writer; {@link #flush()} and {@link
 * #close()} wait for pending writes.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for repository
 * access; the store itself performs its file I/O on an asynchronous thread.
 *
 * @since 0.1.0
 */
public interface DataStore extends AutoCloseable {

    /**
     * Returns the repository for an entity type. The table is opened and loaded on first access.
     *
     * @param type a concrete entity class annotated with {@link Table}
     * @param <T> the entity type
     * @param <ID> the identifier type
     * @return the repository for that type
     */
    <T extends Entity<ID>, ID> Repository<T, ID> repository(Class<T> type);

    /**
     * Starts a transaction; every write stays in memory until {@link Transaction#commit()}. Tables
     * may be opened for the first time through {@link #repository(Class)} inside the transaction;
     * they join the same snapshot and are committed or rolled back with the other tables.
     */
    Transaction transaction();

    /**
     * Runs the callback inside one transaction: it commits when the callback returns normally and
     * rolls back when it throws. This is the callback form of {@link #transaction()}; it never
     * silently keeps a partially applied change.
     *
     * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
     *
     * @param work the work to run inside the transaction
     * @since 0.2.0
     */
    default void transaction(Consumer<Transaction> work) {
        Objects.requireNonNull(work, "work");
        try (Transaction transaction = transaction()) {
            work.accept(transaction);
            transaction.commit();
        }
    }

    /**
     * Runs the callback inside one transaction and returns its result: it commits when the callback
     * returns normally and rolls back when it throws. Use this form when the transaction has to
     * produce a value, such as the row it created.
     *
     * <p>This is a separate method rather than an overload of {@link #transaction(Consumer)}
     * because an expression lambda such as {@code tx -> repository.save(row)} matches both shapes;
     * an overload would make that common call ambiguous at compile time.
     *
     * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
     *
     * @param work the work to run inside the transaction
     * @param <R> the produced value type
     * @return the value returned by the callback
     * @since 0.4.0
     */
    default <R> R transactionReturning(Function<? super Transaction, ? extends R> work) {
        Objects.requireNonNull(work, "work");
        try (Transaction transaction = transaction()) {
            R result = work.apply(transaction);
            transaction.commit();
            return result;
        }
    }

    /** Persists every pending write and waits for the writer to drain. */
    void flush();

    /**
     * Flushes pending writes, releases the store lock and closes the store. Idempotent; later calls
     * do nothing. A repository or transaction operation after close fails with {@code ZERO-5002}.
     */
    @Override
    void close();

    /** A single-threaded transaction spanning every table in this store. */
    interface Transaction extends AutoCloseable {

        /** Persists the staged state and ends the transaction. */
        void commit();

        /**
         * Restores every table to the state captured when the transaction started, including tables
         * that were opened for the first time inside the transaction, and ends it.
         */
        void rollback();

        /** Rolls back when neither {@link #commit()} nor {@link #rollback()} was called. */
        @Override
        void close();
    }
}
