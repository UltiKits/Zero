package com.ultikits.zero.kernel.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A typed repository for one entity table. Reads return the live entity objects; writes validate
 * unique columns and are persisted through the owning store.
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

    /** Returns one page of matching entities, ordered by the query's ordering clauses. */
    Page<T> page(Query query, int index, int size);

    /** Returns one page of all entities in store order. */
    Page<T> page(int index, int size);

    /** The number of rows in the table. */
    long count();

    /** The number of rows matching the query's conditions. */
    long count(Query query);

    /**
     * Returns the first matching entity, honoring the query's ordering clauses.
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
     * Whether at least one row matches the query's conditions.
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
     * Deletes every row matching the query and returns how many rows were removed.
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
