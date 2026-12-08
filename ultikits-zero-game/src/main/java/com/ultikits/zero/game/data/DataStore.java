package com.ultikits.zero.game.data;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A directory of JSON tables with in-memory indexes. Opening a store validates every entity class
 * and loads its table; corrupt files are renamed to {@code *.corrupt-*} before the failure is
 * reported.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}. Transactions
 * are single-threaded and cannot be nested.
 *
 * @since 0.1.0
 */
public final class DataStore {

    private final Path directory;
    private final Map<Class<?>, JsonRepository<?>> repositories = new LinkedHashMap<>();
    private final Map<String, Class<?>> tables = new LinkedHashMap<>();
    private Transaction activeTransaction;
    private boolean closed;

    public DataStore(Path directory, Class<? extends Entity>... entityTypes) {
        this.directory = Objects.requireNonNull(directory, "directory");
        try {
            Files.createDirectories(directory);
        } catch (IOException failure) {
            throw new ZeroException(
                    ErrorCode.DATA_WRITE_FAILED,
                    "cannot create the data directory " + directory,
                    failure);
        }
        for (Class<? extends Entity> type : entityTypes) {
            EntityMetadata<? extends Entity> metadata = EntityMetadata.of(type);
            if (tables.putIfAbsent(metadata.table(), type) != null) {
                throw new ZeroException(
                        ErrorCode.DATA_INVALID_TABLE,
                        "duplicate table '" + metadata.table() + "' for " + type.getName());
            }
            repositories.put(type, new JsonRepository<>(this, metadata, directory));
        }
    }

    /** Returns the repository for an entity type registered at open time. */
    @SuppressWarnings("unchecked")
    public <T extends Entity> Repository<T> repository(Class<T> type) {
        Objects.requireNonNull(type, "type");
        if (closed) {
            throw new IllegalStateException("This data store is closed");
        }
        JsonRepository<?> repository = repositories.get(type);
        if (repository == null) {
            throw new IllegalArgumentException("Unregistered entity type: " + type.getName());
        }
        return (Repository<T>) repository;
    }

    /** Starts a transaction; every write stays in memory until commit. */
    public synchronized Transaction transaction() {
        if (closed) {
            throw new IllegalStateException("This data store is closed");
        }
        if (activeTransaction != null) {
            throw new IllegalStateException("Transactions cannot be nested");
        }
        Transaction transaction = new Transaction();
        activeTransaction = transaction;
        return transaction;
    }

    boolean inTransaction() {
        return activeTransaction != null;
    }

    /** Writes every table; used by commit and close. */
    public synchronized void flush() {
        if (closed) {
            return;
        }
        for (JsonRepository<?> repository : repositories.values()) {
            repository.flush();
        }
    }

    /** Rollbacks an unfinished transaction and releases the store. */
    public synchronized void close() {
        if (closed) {
            return;
        }
        if (activeTransaction != null) {
            activeTransaction.rollback();
        }
        closed = true;
    }

    /** A single-threaded transaction over every table in this store. */
    public final class Transaction implements AutoCloseable {

        private final Map<JsonRepository<?>, List<?>> snapshots = new LinkedHashMap<>();
        private boolean finished;

        private Transaction() {
            for (JsonRepository<?> repository : repositories.values()) {
                snapshots.put(repository, repository.snapshot());
            }
        }

        public synchronized void commit() {
            ensureOpen();
            flush();
            finished = true;
            activeTransaction = null;
        }

        public synchronized void rollback() {
            ensureOpen();
            for (Map.Entry<JsonRepository<?>, List<?>> snapshot : snapshots.entrySet()) {
                restore(snapshot.getKey(), snapshot.getValue());
            }
            finished = true;
            activeTransaction = null;
        }

        @Override
        public synchronized void close() {
            if (!finished) {
                rollback();
            }
        }

        private void ensureOpen() {
            if (finished) {
                throw new IllegalStateException("This transaction has already finished");
            }
        }

        @SuppressWarnings("unchecked")
        private void restore(JsonRepository<?> repository, List<?> snapshot) {
            ((JsonRepository<Entity>) repository).restore((List<Entity>) snapshot);
        }
    }
}
