package com.ultikits.zero.platform.data.json.internal;

import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Page;
import com.ultikits.zero.kernel.data.Query;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** One JSON-backed table. All public methods are serialised on the repository instance. */
final class JsonRepository<T extends Entity<ID>, ID> implements Repository<T, ID> {

    private final JsonDataStore store;
    private final EntityMetadata<T, ID> metadata;
    private final Path file;
    private final Map<ID, T> entities = new LinkedHashMap<>();
    private final Map<ID, Map<String, Object>> rawRows = new LinkedHashMap<>();
    private final Map<String, Map<Object, List<T>>> indexes = new LinkedHashMap<>();
    private final Set<String> indexedColumns = new HashSet<>();

    JsonRepository(JsonDataStore store, EntityMetadata<T, ID> metadata, Path directory) {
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
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Object parsed = Json.parse(text);
            List<?> rows;
            if (parsed instanceof List<?> legacy) {
                rows = legacy;
            } else if (parsed instanceof Map<?, ?> document
                    && document.get("rows") instanceof List<?> documentRows) {
                Object version = document.get("version");
                if (version != null
                        && !(version instanceof Number number && number.intValue() == 1)) {
                    throw new IllegalArgumentException(
                            "unsupported table schema version: " + version);
                }
                rows = documentRows;
            } else {
                throw new IllegalArgumentException("table must be an array or a schema object");
            }
            for (Object row : rows) {
                if (!(row instanceof Map<?, ?> map)) {
                    throw new IllegalArgumentException("table rows must be objects");
                }
                T entity = metadata.fromMap(map);
                ID id = entity.id();
                if (entities.putIfAbsent(id, entity) != null) {
                    throw new IllegalArgumentException("duplicate entity id: " + id);
                }
                rawRows.put(id, toStringMap(map));
            }
        } catch (IOException | RuntimeException failure) {
            if (!store.quarantine(file, failure)) {
                throw new ZeroException(
                        ErrorCode.DATA_CORRUPT,
                        "cannot read table " + metadata.table() + " from " + file,
                        failure);
            }
            entities.clear();
            rawRows.clear();
            indexes.clear();
            indexedColumns.clear();
        }
    }

    private static Map<String, Object> toStringMap(Map<?, ?> map) {
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            copy.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return copy;
    }

    @Override
    public synchronized Optional<T> find(ID id) {
        ensureOpen();
        return Optional.ofNullable(entities.get(id));
    }

    @Override
    public synchronized List<T> findAll() {
        ensureOpen();
        return List.copyOf(entities.values());
    }

    @Override
    public synchronized T save(T entity) {
        ensureOpen();
        Objects.requireNonNull(entity, "entity");
        metadata.assignId(entity, entities.values());
        ID id = entity.id();
        if (metadata.uniqueConflict(entity, entities.values())) {
            throw new IllegalArgumentException(
                    "duplicate value for unique column '"
                            + metadata.describeUniqueConflict(entity)
                            + "' in table "
                            + metadata.table());
        }
        T previous = entities.put(id, entity);
        indexRemove(previous);
        Map<String, Object> raw = metadata.toMap(entity, rawRows.get(id));
        rawRows.put(id, raw);
        indexAdd(entity);
        persist();
        return entity;
    }

    @Override
    public synchronized boolean delete(ID id) {
        ensureOpen();
        T removed = entities.remove(id);
        if (removed == null) {
            return false;
        }
        rawRows.remove(id);
        indexRemove(removed);
        persist();
        return true;
    }

    @Override
    public synchronized List<T> query(Query query) {
        ensureOpen();
        Objects.requireNonNull(query, "query");
        return List.copyOf(window(query, matching(query)));
    }

    @Override
    public synchronized Page<T> page(Query query, int index, int size) {
        Objects.requireNonNull(query, "query");
        List<T> all = query(query);
        return pageOf(all, index, size);
    }

    @Override
    public synchronized Page<T> page(int index, int size) {
        ensureOpen();
        return pageOf(new ArrayList<>(entities.values()), index, size);
    }

    @Override
    public synchronized long count() {
        ensureOpen();
        return entities.size();
    }

    @Override
    public synchronized long count(Query query) {
        ensureOpen();
        Objects.requireNonNull(query, "query");
        // COUNT matches the filter, not the result window.
        return matching(query).size();
    }

    private List<T> matching(Query query) {
        Objects.requireNonNull(query, "query");
        List<T> candidates = candidates(query);
        List<T> result = new ArrayList<>();
        for (T entity : candidates) {
            if (metadata.matches(entity, query)) {
                result.add(entity);
            }
        }
        if (!query.orders().isEmpty()) {
            result.sort(metadata.comparator(query));
        }
        return result;
    }

    private static <V> List<V> window(Query query, List<V> all) {
        int from = Math.min(query.offset(), all.size());
        int to = all.size();
        if (query.limit().isPresent()) {
            to = (int) Math.min((long) from + query.limit().getAsInt(), all.size());
        }
        return all.subList(from, to);
    }

    private static <V> Page<V> pageOf(List<V> all, int index, int size) {
        if (index < 0) {
            throw new IllegalArgumentException("page index must not be negative");
        }
        if (size < 1) {
            throw new IllegalArgumentException("page size must be positive");
        }
        long total = all.size();
        int from = (int) Math.min((long) index * size, all.size());
        int to = Math.min(from + size, all.size());
        return new Page<>(all.subList(from, to), index, size, total);
    }

    private List<T> candidates(Query query) {
        Query.Condition equality =
                query.conditions().stream()
                        .filter(condition -> condition.op() == Query.Op.EQUAL)
                        .findFirst()
                        .orElse(null);
        if (equality == null) {
            return new ArrayList<>(entities.values());
        }
        Map<Object, List<T>> index = indexFor(equality.column());
        Object key = metadata.indexKeyFor(equality.column(), equality.value());
        List<T> candidates = index.get(key);
        return candidates == null ? List.of() : new ArrayList<>(candidates);
    }

    private Map<Object, List<T>> indexFor(String column) {
        if (indexedColumns.contains(column)) {
            return indexes.get(column);
        }
        Map<Object, List<T>> index = new HashMap<>();
        for (T entity : entities.values()) {
            Object value = metadata.valueOf(entity, column);
            index.computeIfAbsent(metadata.indexKey(value), ignored -> new ArrayList<>())
                    .add(entity);
        }
        indexes.put(column, index);
        indexedColumns.add(column);
        return index;
    }

    private void indexAdd(T entity) {
        for (String column : indexedColumns) {
            Object value = metadata.valueOf(entity, column);
            indexes.get(column)
                    .computeIfAbsent(metadata.indexKey(value), ignored -> new ArrayList<>())
                    .add(entity);
        }
    }

    private void indexRemove(T entity) {
        if (entity == null) {
            return;
        }
        for (String column : indexedColumns) {
            Object value = metadata.valueOf(entity, column);
            List<T> entries = indexes.get(column).get(metadata.indexKey(value));
            if (entries != null) {
                entries.removeIf(candidate -> Objects.equals(candidate.id(), entity.id()));
                if (entries.isEmpty()) {
                    indexes.get(column).remove(metadata.indexKey(value));
                }
            }
        }
    }

    synchronized List<Map<String, Object>> snapshot() {
        List<Map<String, Object>> rows = new ArrayList<>(entities.size());
        for (Map.Entry<ID, T> entry : entities.entrySet()) {
            Map<String, Object> raw = rawRows.get(entry.getKey());
            rows.add(metadata.toMap(entry.getValue(), raw));
        }
        return rows;
    }

    synchronized void restore(List<Map<String, Object>> rows) {
        entities.clear();
        rawRows.clear();
        indexes.clear();
        indexedColumns.clear();
        for (Map<String, Object> row : rows) {
            T entity = metadata.fromMap(row);
            entities.put(entity.id(), entity);
            rawRows.put(entity.id(), new LinkedHashMap<>(row));
        }
    }

    synchronized void flush() {
        writeNow();
    }

    /** Writes a consistent snapshot of this table; called by the store's single writer. */
    void writeNow() {
        List<Map<String, Object>> rows;
        synchronized (this) {
            rows = snapshot();
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("version", 1);
        document.put("table", metadata.table());
        document.put("rows", rows);
        String json = Json.write(document);
        try {
            Path directory = file.getParent();
            if (directory != null) {
                Files.createDirectories(directory);
            }
            Path temporary = Files.createTempFile(directory, metadata.table(), ".tmp");
            try {
                Files.writeString(temporary, json, StandardCharsets.UTF_8);
                try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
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

    private void persist() {
        if (store.inTransaction()) {
            return;
        }
        store.markDirty(this);
    }

    private void ensureOpen() {
        store.ensureOpen();
    }

    /** The table file path; used by diagnostics. */
    Path file() {
        return file;
    }

    /** Marks every row dirty after a transaction commit. */
    void markAllDirty() {
        store.markDirty(this);
    }

    /** The timestamped quarantine name used for corrupt files. */
    static String corruptName(String fileName) {
        return fileName + ".corrupt-" + Instant.now().toEpochMilli();
    }
}
