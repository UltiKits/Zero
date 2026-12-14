package com.ultikits.zero.kernel.data;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Owns the data directory, repositories and transactions for one runtime. Obtain the store from
 * {@code Zero.dataStore()} or by injection. Access a repository through {@link #repository(Class)}
 * or {@code Zero.data(Class)}.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} for repository
 * calls and transactions. The built-in JSON store reads each table synchronously when first opened.
 * Ordinary writes update memory immediately and a single writer persists dirty tables
 * asynchronously. Flush, transaction commit and shutdown can block the caller.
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
     * Snapshots all open tables. A table opened during the transaction joins its snapshot. Closing
     * an unfinished transaction restores the in-memory rows. Transactions cannot nest. Each JSON
     * file is written separately, so a disk failure can leave tables out of sync.
     */
    Transaction transaction();

    /**
     * Commits when the callback returns normally and rolls back in memory when it throws. A failure
     * during {@link Transaction#commit()} occurs after the callback has returned. Check the stored
     * data before retrying an operation that could be applied twice.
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

    /**
     * Waits for the writer to drain. The JSON store uses the configured flush timeout, which
     * defaults to five seconds. A timeout does not cancel the write.
     *
     * @throws com.ultikits.zero.kernel.runtime.ZeroException on writer failure or timeout
     */
    void flush();

    /**
     * Closes the store and releases its lock. The built-in JSON backend writes all open tables
     * synchronously without applying the flush timeout. The runtime owns shutdown. Repeated calls
     * have no effect. Repository calls after close fail with {@code ZERO-5002}.
     */
    @Override
    void close();

    /** A single-threaded transaction spanning every table in this store. */
    interface Transaction extends AutoCloseable {

        /**
         * Ends the transaction and waits for the writer through {@link DataStore#flush()}. The JSON
         * store cannot roll back a transaction once the commit has reached this wait.
         */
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
