package com.ultikits.zero.game.data;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** One JSON-backed table. All methods are serialised on the repository instance. */
final class JsonRepository<T extends Entity> implements Repository<T> {

    private final DataStore store;
    private final EntityMetadata<T> metadata;
    private final Path file;
    private final Map<String, T> entities = new LinkedHashMap<>();

    JsonRepository(DataStore store, EntityMetadata<T> metadata, Path directory) {
        this.store = Objects.requireNonNull(store, "store");
        this.metadata = Objects.requireNonNull(metadata, "metadata");
        this.file = directory.resolve(metadata.table() + ".json");
        load();
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            Object parsed = Json.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (!(parsed instanceof List<?> rows)) {
                throw new IllegalArgumentException("table root must be an array");
            }
            for (Object row : rows) {
                if (!(row instanceof Map<?, ?> map)) {
                    throw new IllegalArgumentException("table rows must be objects");
                }
                T entity = metadata.fromMap(map);
                if (entities.putIfAbsent(entity.id(), entity) != null) {
                    throw new IllegalArgumentException("duplicate entity id: " + entity.id());
                }
            }
        } catch (IOException | RuntimeException failure) {
            quarantine(failure);
            throw new ZeroException(
                    ErrorCode.DATA_CORRUPT,
                    "cannot read table " + metadata.table() + " from " + file,
                    failure);
        }
    }

    private void quarantine(Exception failure) {
        Path corrupt;
        try {
            corrupt =
                    file.resolveSibling(
                            file.getFileName() + ".corrupt-" + Instant.now().toEpochMilli());
            Files.move(file, corrupt, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException moveFailure) {
            failure.addSuppressed(moveFailure);
        }
    }

    @Override
    public synchronized Optional<T> find(String id) {
        return Optional.ofNullable(entities.get(id));
    }

    @Override
    public synchronized List<T> findAll() {
        return List.copyOf(entities.values());
    }

    @Override
    public synchronized T save(T entity) {
        Objects.requireNonNull(entity, "entity");
        if (entity.id() == null || entity.id().isBlank()) {
            entity.id(UUID.randomUUID().toString());
        }
        if (metadata.uniqueConflict(entity, entities.values())) {
            throw new IllegalArgumentException(
                    "duplicate value for unique column '"
                            + metadata.describeUniqueConflict(entity)
                            + "' in table "
                            + metadata.table());
        }
        entities.put(entity.id(), entity);
        persist();
        return entity;
    }

    @Override
    public synchronized boolean delete(String id) {
        T removed = entities.remove(id);
        if (removed == null) {
            return false;
        }
        persist();
        return true;
    }

    @Override
    public synchronized List<T> query(Query query) {
        Objects.requireNonNull(query, "query");
        List<T> result = new ArrayList<>();
        for (T entity : entities.values()) {
            if (metadata.matches(entity, query)) {
                result.add(entity);
            }
        }
        return List.copyOf(result);
    }

    @Override
    public synchronized Page<T> page(int index, int size) {
        if (index < 0) {
            throw new IllegalArgumentException("page index must not be negative");
        }
        if (size < 1) {
            throw new IllegalArgumentException("page size must be positive");
        }
        List<T> all = new ArrayList<>(entities.values());
        long total = all.size();
        int from = Math.min(index * size, all.size());
        int to = Math.min(from + size, all.size());
        return new Page<>(all.subList(from, to), index, size, total);
    }

    @Override
    public synchronized long count() {
        return entities.size();
    }

    void persist() {
        if (store.inTransaction()) {
            return;
        }
        write();
    }

    synchronized void flush() {
        write();
    }

    synchronized List<T> snapshot() {
        return List.copyOf(entities.values());
    }

    synchronized void restore(List<T> snapshot) {
        entities.clear();
        for (T entity : snapshot) {
            entities.put(entity.id(), entity);
        }
    }

    private void write() {
        List<Object> rows = new ArrayList<>(entities.size());
        for (T entity : entities.values()) {
            rows.add(metadata.toMap(entity));
        }
        String json = Json.write(rows);
        try {
            Path directory = file.getParent();
            if (directory != null) {
                Files.createDirectories(directory);
            }
            Path temporary = Files.createTempFile(directory, metadata.table(), ".tmp");
            try {
                Files.writeString(temporary, json, StandardCharsets.UTF_8);
                try {
                    Files.move(
                            temporary,
                            file,
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException failure) {
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException failure) {
            throw new ZeroException(
                    ErrorCode.DATA_WRITE_FAILED,
                    "cannot write table " + metadata.table() + " to " + file,
                    failure);
        }
    }
}
