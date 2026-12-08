package com.ultikits.zero.game.data;

import java.util.List;
import java.util.Optional;

/**
 * A typed repository. Reads return the live entity objects; writes validate unique columns and
 * persist atomically unless a transaction is active.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @param <T> the entity type
 * @since 0.1.0
 */
public interface Repository<T extends Entity> {

    Optional<T> find(String id);

    List<T> findAll();

    T save(T entity);

    boolean delete(String id);

    List<T> query(Query query);

    Page<T> page(int index, int size);

    long count();
}
