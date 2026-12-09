package com.ultikits.zero.kernel.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Exercises the convenience defaults without a platform: the transaction and repository helpers.
 */
class DataStoreDefaultsTest {

    @Test
    void transactionCallbackCommitsOnReturn() {
        FakeStore store = new FakeStore();

        store.transaction(transaction -> {});

        assertThat(store.committed).isTrue();
        assertThat(store.rolledBack).isFalse();
    }

    @Test
    void transactionCallbackRollsBackOnThrow() {
        FakeStore store = new FakeStore();

        assertThatThrownBy(
                        () ->
                                store.transaction(
                                        transaction -> {
                                            throw new IllegalStateException("boom");
                                        }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(store.rolledBack).isTrue();
        assertThat(store.committed).isFalse();
    }

    @Test
    void repositoryConveniencesDelegateToTheCoreMethods() {
        FakeRepository repository = new FakeRepository();
        FakeEntity first = repository.save(new FakeEntity("Ada"));
        FakeEntity second = repository.save(new FakeEntity("Grace"));

        assertThat(repository.exists(first.id())).isTrue();
        assertThat(repository.exists("missing")).isFalse();
        assertThat(repository.saveAll(List.of(new FakeEntity("Linus")))).hasSize(1);
        assertThat(repository.count()).isEqualTo(3);
        assertThat(repository.deleteAll(Query.where("name", second.name))).isEqualTo(1);
        assertThat(repository.count()).isEqualTo(2);
        assertThat(repository.deleteAll()).isEqualTo(2);
        assertThat(repository.count()).isZero();
    }

    @Test
    void pagesExposeTheQueryWindow() {
        FakeRepository repository = new FakeRepository();
        repository.save(new FakeEntity("Ada"));
        repository.save(new FakeEntity("Grace"));
        Page<FakeEntity> page = repository.page(Query.all(), 1, 1);
        assertThat(page.content()).hasSize(1);
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.index()).isEqualTo(1);
    }

    private static final class FakeStore implements DataStore {

        private boolean committed;
        private boolean rolledBack;

        @Override
        public <T extends Entity<ID>, ID> Repository<T, ID> repository(Class<T> type) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Transaction transaction() {
            return new Transaction() {
                @Override
                public void commit() {
                    committed = true;
                }

                @Override
                public void rollback() {
                    rolledBack = true;
                }

                @Override
                public void close() {
                    if (!committed) {
                        rolledBack = true;
                    }
                }
            };
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
    }

    private static final class FakeRepository implements Repository<FakeEntity, String> {

        private final Map<String, FakeEntity> rows = new LinkedHashMap<>();
        private int nextId = 1;

        @Override
        public Optional<FakeEntity> find(String id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public List<FakeEntity> findAll() {
            return List.copyOf(rows.values());
        }

        @Override
        public FakeEntity save(FakeEntity entity) {
            if (entity.id() == null) {
                entity.id("id-" + nextId++);
            }
            rows.put(entity.id(), entity);
            return entity;
        }

        @Override
        public boolean delete(String id) {
            return rows.remove(id) != null;
        }

        @Override
        public List<FakeEntity> query(Query query) {
            List<FakeEntity> result = new ArrayList<>();
            for (FakeEntity entity : rows.values()) {
                if (matches(entity, query)) {
                    result.add(entity);
                }
            }
            return List.copyOf(result);
        }

        @Override
        public Page<FakeEntity> page(Query query, int index, int size) {
            List<FakeEntity> all = query(query);
            int from = Math.min(index * size, all.size());
            int to = Math.min(from + size, all.size());
            return new Page<>(all.subList(from, to), index, size, all.size());
        }

        @Override
        public Page<FakeEntity> page(int index, int size) {
            return page(Query.all(), index, size);
        }

        @Override
        public long count() {
            return rows.size();
        }

        @Override
        public long count(Query query) {
            return query(query).size();
        }

        private static boolean matches(FakeEntity entity, Query query) {
            for (Query.Condition condition : query.conditions()) {
                String actual = condition.column().equals("id") ? entity.id() : entity.name;
                if (!Objects.equals(actual, condition.value())) {
                    return false;
                }
            }
            return true;
        }
    }

    private static final class FakeEntity extends Entity<String> {

        private final String name;

        private FakeEntity(String name) {
            this.name = name;
        }
    }
}
