package com.ultikits.zero.platform.data.json.internal;

import com.ultikits.zero.game.runtime.Scheduler;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * JSON-backed data store: one lazy table per entity class, an in-memory equality index, and a
 * single asynchronous writer that coalesces dirty tables.
 */
public final class JsonDataStore implements DataStore {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final Path directory;
    private final Scheduler scheduler;
    private final Logger logger;
    private final Duration flushTimeout;
    private final Object lock = new Object();
    private final Object writeLock = new Object();
    private final Map<Class<?>, JsonRepository<?, ?>> repositories = new LinkedHashMap<>();
    private final Map<String, Class<?>> tables = new LinkedHashMap<>();
    private final Set<JsonRepository<?, ?>> dirty = new LinkedHashSet<>();
    private final Set<TaskHandle> tasks = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final FileChannel lockChannel;
    private final FileLock fileLock;

    private CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);
    private boolean scheduling;
    private boolean closed;
    private boolean closing;
    private volatile Throwable writeFailure;
    private TransactionImpl activeTransaction;

    public JsonDataStore(
            Path directory, Scheduler scheduler, Logger logger, Duration flushTimeout) {
        this.directory = Objects.requireNonNull(directory, "directory");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.flushTimeout = Objects.requireNonNull(flushTimeout, "flushTimeout");
        if (flushTimeout.isNegative() || flushTimeout.isZero()) {
            throw new IllegalArgumentException("flush timeout must be positive");
        }
        try {
            Files.createDirectories(directory);
            this.lockChannel =
                    FileChannel.open(
                            directory.resolve(".lock"),
                            StandardOpenOption.CREATE,
                            StandardOpenOption.WRITE);
            FileLock acquired;
            try {
                acquired = lockChannel.tryLock();
            } catch (OverlappingFileLockException failure) {
                acquired = null;
            }
            if (acquired == null) {
                lockChannel.close();
                throw new ZeroException(
                        ErrorCode.DATA_LOCKED, "data directory is already in use: " + directory);
            }
            this.fileLock = acquired;
        } catch (IOException failure) {
            throw new ZeroException(
                    ErrorCode.DATA_WRITE_FAILED,
                    "cannot open the data directory " + directory,
                    failure);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Entity<ID>, ID> Repository<T, ID> repository(Class<T> type) {
        Objects.requireNonNull(type, "type");
        synchronized (lock) {
            ensureOpen();
            JsonRepository<?, ?> existing = repositories.get(type);
            if (existing != null) {
                return (Repository<T, ID>) existing;
            }
            EntityMetadata<T, ID> metadata = EntityMetadata.of(type);
            if (tables.putIfAbsent(metadata.table(), type) != null) {
                throw new ZeroException(
                        ErrorCode.DATA_INVALID_TABLE,
                        "duplicate table '" + metadata.table() + "' for " + type.getName());
            }
            JsonRepository<T, ID> created = new JsonRepository<>(this, metadata, directory);
            repositories.put(type, created);
            if (activeTransaction != null) {
                activeTransaction.snapshot(created);
            }
            return created;
        }
    }

    @Override
    public Transaction transaction() {
        synchronized (lock) {
            ensureOpen();
            if (activeTransaction != null) {
                throw new IllegalStateException("transactions cannot be nested");
            }
            activeTransaction = new TransactionImpl();
            return activeTransaction;
        }
    }

    @Override
    public void flush() {
        long deadline = System.nanoTime() + flushTimeout.toNanos();
        while (true) {
            CompletableFuture<Void> current;
            synchronized (lock) {
                if (closed) {
                    return;
                }
                scheduleDrainLocked();
                if (!scheduling && dirty.isEmpty()) {
                    Throwable failure = writeFailure;
                    if (failure != null) {
                        throw writeFailure(failure);
                    }
                    return;
                }
                current = pending;
            }
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                throw timeout();
            }
            try {
                current.get(remaining, TimeUnit.NANOSECONDS);
            } catch (TimeoutException failure) {
                throw timeout();
            } catch (ExecutionException failure) {
                Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                throw new ZeroException(
                        ErrorCode.DATA_WRITE_FAILED,
                        "cannot flush the data store: " + cause.getMessage(),
                        cause);
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                throw new ZeroException(
                        ErrorCode.DATA_WRITE_FAILED,
                        "interrupted while flushing the data store",
                        failure);
            }
        }
    }

    private void flushSynchronously() {
        synchronized (writeLock) {
            for (JsonRepository<?, ?> repository : repositories.values()) {
                repository.writeNow();
            }
        }
        writeFailure = null;
        synchronized (lock) {
            dirty.clear();
            pending = CompletableFuture.completedFuture(null);
        }
    }

    private ZeroException writeFailure(Throwable failure) {
        return new ZeroException(
                ErrorCode.DATA_WRITE_FAILED,
                "cannot flush the data store: " + failure.getMessage(),
                failure);
    }

    private ZeroException timeout() {
        return new ZeroException(
                ErrorCode.DATA_TRANSACTION_TIMEOUT,
                "timed out after " + flushTimeout.toMillis() + " ms waiting for data writes");
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (closed) {
                return;
            }
            if (closing) {
                return;
            }
            closing = true;
        }
        RuntimeException failure = null;
        try {
            flushSynchronously();
        } catch (RuntimeException exception) {
            failure = exception;
        }
        synchronized (lock) {
            closed = true;
            closing = false;
            dirty.clear();
            for (TaskHandle task : tasks) {
                task.cancel();
            }
            tasks.clear();
        }
        try {
            fileLock.release();
            lockChannel.close();
        } catch (IOException exception) {
            logger.log(Level.WARNING, PREFIX + "cannot release the data store lock", exception);
        }
        try {
            Files.deleteIfExists(directory.resolve(".lock"));
        } catch (IOException exception) {
            logger.log(Level.FINE, PREFIX + "cannot delete the data store lock file", exception);
        }
        if (failure != null) {
            throw failure;
        }
    }

    void ensureOpen() {
        if (closed || closing) {
            throw new ZeroException(ErrorCode.LIFECYCLE_CLOSED, "the data store is closed");
        }
    }

    boolean inTransaction() {
        synchronized (lock) {
            return activeTransaction != null;
        }
    }

    void markDirty(JsonRepository<?, ?> repository) {
        synchronized (lock) {
            ensureOpen();
            if (activeTransaction != null) {
                return;
            }
            dirty.add(repository);
            scheduleDrainLocked();
        }
    }

    private void scheduleDrainLocked() {
        if (scheduling || dirty.isEmpty()) {
            return;
        }
        scheduling = true;
        List<JsonRepository<?, ?>> batch = new ArrayList<>(dirty);
        dirty.clear();
        CompletableFuture<Void> stage = new CompletableFuture<>();
        pending = pending.thenCombine(stage, (ignoredLeft, ignoredRight) -> null);
        try {
            TaskHandle handle = scheduler.runAsync(() -> drain(batch, stage));
            tasks.add(handle);
        } catch (RuntimeException failure) {
            scheduling = false;
            stage.completeExceptionally(failure);
            throw failure;
        }
    }

    private void drain(List<JsonRepository<?, ?>> batch, CompletableFuture<Void> stage) {
        Throwable failure = null;
        synchronized (writeLock) {
            for (JsonRepository<?, ?> repository : batch) {
                try {
                    repository.writeNow();
                } catch (RuntimeException | Error exception) {
                    failure = exception;
                    break;
                }
            }
        }
        synchronized (lock) {
            scheduling = false;
            if (failure == null) {
                writeFailure = null;
                stage.complete(null);
                scheduleDrainLocked();
            } else {
                writeFailure = failure;
                dirty.clear();
                stage.completeExceptionally(failure);
            }
        }
    }

    boolean quarantine(Path file, Exception failure) {
        Path target =
                file.resolveSibling(JsonRepository.corruptName(file.getFileName().toString()));
        try {
            Files.move(
                    file,
                    target,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            logger.log(
                    Level.WARNING,
                    PREFIX
                            + ErrorCode.DATA_CORRUPT
                            + " corrupt data file "
                            + file
                            + " was renamed to "
                            + target,
                    failure);
            return true;
        } catch (IOException moveFailure) {
            logger.log(
                    Level.SEVERE,
                    PREFIX
                            + ErrorCode.DATA_CORRUPT
                            + " cannot quarantine corrupt data file "
                            + file,
                    moveFailure);
            return false;
        }
    }

    private final class TransactionImpl implements Transaction {

        private final Map<JsonRepository<?, ?>, List<Map<String, Object>>> snapshots =
                new LinkedHashMap<>();
        private boolean finished;

        private TransactionImpl() {
            for (JsonRepository<?, ?> repository : repositories.values()) {
                snapshot(repository);
            }
        }

        /** Adds a table opened after the transaction started to the rollback snapshot. */
        private void snapshot(JsonRepository<?, ?> repository) {
            snapshots.put(repository, repository.snapshot());
        }

        @Override
        public void commit() {
            synchronized (lock) {
                ensureActive();
                activeTransaction = null;
                finished = true;
                for (JsonRepository<?, ?> repository : repositories.values()) {
                    repository.markAllDirty();
                }
            }
            flush();
        }

        @Override
        public void rollback() {
            synchronized (lock) {
                ensureActive();
                activeTransaction = null;
                finished = true;
                for (Map.Entry<JsonRepository<?, ?>, List<Map<String, Object>>> snapshot :
                        snapshots.entrySet()) {
                    snapshot.getKey().restore(snapshot.getValue());
                }
            }
        }

        @Override
        public void close() {
            if (!finished) {
                rollback();
            }
        }

        private void ensureActive() {
            if (finished) {
                throw new IllegalStateException("this transaction has already finished");
            }
        }
    }
}
