package com.ultikits.zero.kernel.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A typed repository for one entity table. Reads return the live entity objects; writes validate
 * unique columns and are persisted through the owning store. Save a replacement with the same
 * identifier when updating a row. Mutating a live entity in place can change a stored field before
 * validation and leave an index pointing to the old value.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @param <T> the entity type
 * @param <ID> the identifier type
 * @since 0.1.0
 */
public interface Repository<T extends Entity<ID>, ID> {

    /** Finds an entity by identifier. */
    Optional<T> find(ID id);

    /** Returns every entity in insertion order unless the store defines another stable order. */
    List<T> findAll();

    /** Inserts or replaces an entity; a missing identifier is assigned by the store. */
    T save(T entity);

    /** Removes an entity by identifier; returns whether a row existed. */
    boolean delete(ID id);

    /** Returns matching entities, ordered by the query's ordering clauses. */
    List<T> query(Query query);

    /** Returns a zero-based page within the ordered result window after offset and limit. */
    Page<T> page(Query query, int index, int size);

    /** Returns one page of all entities in store order. */
    Page<T> page(int index, int size);

    /** The number of rows in the table. */
    long count();

    /** Counts rows satisfying the conditions, ignoring the query offset and limit. */
    long count(Query query);

    /**
     * Returns the first entity in the ordered window after offset and limit.
     *
     * @param query the filter and ordering
     * @return the first match, or an empty optional when nothing matches
     * @since 0.3.0
     */
    default Optional<T> findFirst(Query query) {
        Objects.requireNonNull(query, "query");
        return query(query).stream().findFirst();
    }

    /**
     * Whether any row matches the conditions. Like {@link #count(Query)}, this ignores offset and
     * limit.
     *
     * @param query the filter
     * @return {@code true} when at least one row matches
     * @since 0.3.0
     */
    default boolean exists(Query query) {
        Objects.requireNonNull(query, "query");
        return count(query) > 0;
    }

    /**
     * Whether a row with this identifier exists.
     *
     * @param id the identifier
     * @return {@code true} when the row exists
     * @since 0.2.0
     */
    default boolean exists(ID id) {
        Objects.requireNonNull(id, "id");
        return find(id).isPresent();
    }

    /**
     * Saves every entity in iteration order and returns the saved instances. A missing identifier
     * is assigned by the store, exactly like {@link #save}.
     *
     * @param entities the entities to save
     * @return the saved entities, in input order
     * @since 0.2.0
     */
    default List<T> saveAll(Collection<? extends T> entities) {
        Objects.requireNonNull(entities, "entities");
        List<T> saved = new ArrayList<>(entities.size());
        for (T entity : entities) {
            saved.add(save(entity));
        }
        return List.copyOf(saved);
    }

    /**
     * Deletes the rows in the query window, respecting ordering, offset and limit.
     *
     * @param query the filter
     * @return the number of removed rows
     * @since 0.2.0
     */
    default int deleteAll(Query query) {
        Objects.requireNonNull(query, "query");
        int removed = 0;
        for (T entity : query(query)) {
            if (delete(entity.id())) {
                removed++;
            }
        }
        return removed;
    }

    /**
     * Deletes every row in the table and returns how many rows were removed.
     *
     * @return the number of removed rows
     * @since 0.2.0
     */
    default int deleteAll() {
        int removed = 0;
        for (T entity : findAll()) {
            if (delete(entity.id())) {
                removed++;
            }
        }
        return removed;
    }
}
