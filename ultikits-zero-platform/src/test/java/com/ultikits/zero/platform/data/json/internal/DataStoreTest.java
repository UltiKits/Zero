package com.ultikits.zero.platform.data.json.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.game.runtime.Scheduler;
import com.ultikits.zero.game.runtime.Ticks;
import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Page;
import com.ultikits.zero.kernel.data.Query;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.data.Table;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.kernel.runtime.spi.TaskHandle;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataStoreTest {

    private static final Logger LOGGER = Logger.getLogger("data-store-test");

    @TempDir Path directory;

    @Test
    void persistsAndReloadsEntities() {
        TestScheduler scheduler = new TestScheduler(false);
        JsonDataStore store = newStore(scheduler);
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        PlayerEntity saved = repository.save(new PlayerEntity("Ada", "ada@example.com", 1));
        assertThat(saved.id()).isNotBlank();
        store.close();

        JsonDataStore reopened = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> again = reopened.repository(PlayerEntity.class);
        assertThat(again.find(saved.id())).get().extracting(PlayerEntity::name).isEqualTo("Ada");
        reopened.close();
    }

    @Test
    void theQueryWindowAndLikeNarrowResults() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        repository.save(new PlayerEntity("Ada", "ada@example.com", 10));
        repository.save(new PlayerEntity("Grace", "grace@example.com", 30));
        repository.save(new PlayerEntity("Linus", "linus@example.com", 20));

        assertThat(repository.query(Query.all().orderBy("score").offset(1).limit(1)))
                .extracting(PlayerEntity::name)
                .containsExactly("Linus");

        Page<PlayerEntity> page =
                repository.page(Query.all().orderBy("score").offset(1).limit(2), 0, 1);
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.content()).extracting(PlayerEntity::name).containsExactly("Linus");
        assertThat(page.hasNext()).isTrue();

        assertThat(repository.count(Query.all().offset(5))).isEqualTo(3);
        assertThat(repository.query(Query.where("name", Query.Op.LIKE, "A%")))
                .extracting(PlayerEntity::name)
                .containsExactly("Ada");
        assertThat(repository.query(Query.where("name", Query.Op.LIKE, "_da")))
                .extracting(PlayerEntity::name)
                .containsExactly("Ada");
        assertThat(repository.query(Query.where("name", Query.Op.LIKE, "%r%")))
                .extracting(PlayerEntity::name)
                .containsExactly("Grace");
        assertThat(repository.query(Query.where("score", Query.Op.LIKE, "1%"))).isEmpty();

        int removed = repository.deleteAll(Query.all().orderBy("score").offset(1));
        assertThat(removed).isEqualTo(2);
        assertThat(repository.query(Query.all()))
                .extracting(PlayerEntity::name)
                .containsExactly("Ada");
        store.close();
    }

    @Test
    void writesAreQueuedUntilTheWriterRuns() throws IOException {
        TestScheduler scheduler = new TestScheduler(true);
        JsonDataStore store = newStore(scheduler);
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        repository.save(new PlayerEntity("Ada", "ada@example.com", 1));
        assertThat(Files.exists(directory.resolve("players.json"))).isFalse();

        scheduler.runAll();
        store.flush();
        assertThat(Files.readString(directory.resolve("players.json")))
                .contains("\"version\":1")
                .contains("\"table\":\"players\"")
                .contains("Ada");
        store.close();
    }

    @Test
    void queriesOrdersAndPages() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        repository.save(new PlayerEntity("Ada", "ada@example.com", 10));
        repository.save(new PlayerEntity("Grace", "grace@example.com", 30));
        repository.save(new PlayerEntity("Linus", "linus@example.com", 20));

        assertThat(repository.query(Query.where("name", "Ada"))).hasSize(1);
        assertThat(repository.query(Query.all().orderBy("score", false)))
                .extracting(PlayerEntity::name)
                .containsExactly("Grace", "Linus", "Ada");
        assertThat(repository.query(Query.all().orderByDesc("score")))
                .extracting(PlayerEntity::name)
                .containsExactly("Grace", "Linus", "Ada");
        assertThat(repository.findFirst(Query.all().orderByDesc("score")))
                .get()
                .extracting(PlayerEntity::name)
                .isEqualTo("Grace");
        assertThat(repository.exists(Query.where("name", "Ada"))).isTrue();
        assertThat(repository.exists(Query.where("name", "Nobody"))).isFalse();
        Page<PlayerEntity> page = repository.page(Query.all().orderBy("score"), 0, 2);
        assertThat(page.content()).extracting(PlayerEntity::name).containsExactly("Ada", "Linus");
        assertThat(page.total()).isEqualTo(3);
        assertThat(repository.count(Query.where("name", "Ada"))).isEqualTo(1);
        store.close();
    }

    @Test
    void longIdentifiersAreAssignedAndReloaded() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<Counter, Long> repository = store.repository(Counter.class);
        Counter first = repository.save(new Counter("a"));
        Counter second = repository.save(new Counter("b"));
        assertThat(first.id()).isEqualTo(1L);
        assertThat(second.id()).isEqualTo(2L);
        store.close();

        JsonDataStore reopened = newStore(new TestScheduler(false));
        Repository<Counter, Long> again = reopened.repository(Counter.class);
        assertThat(again.find(1L)).get().extracting(Counter::label).isEqualTo("a");
        reopened.close();
    }

    @Test
    void uniqueColumnsRejectDuplicates() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        repository.save(new PlayerEntity("Ada", "same@example.com", 1));

        assertThatThrownBy(() -> repository.save(new PlayerEntity("Grace", "same@example.com", 2)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
        store.close();
    }

    @Test
    void deleteRemovesAndPersists() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        PlayerEntity player = repository.save(new PlayerEntity("Ada", "ada@example.com", 1));
        assertThat(repository.delete(player.id())).isTrue();
        assertThat(repository.delete(player.id())).isFalse();
        assertThat(repository.count()).isZero();
        store.close();
    }

    @Test
    void transactionRollbackRestoresFieldValues() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        PlayerEntity first = repository.save(new PlayerEntity("Ada", "ada@example.com", 10));

        DataStore.Transaction transaction = store.transaction();
        PlayerEntity live = repository.find(first.id()).orElseThrow();
        live.score = 99;
        repository.save(live);
        assertThat(repository.find(first.id()))
                .get()
                .extracting(entity -> entity.score)
                .isEqualTo(99);
        transaction.rollback();
        assertThat(repository.find(first.id()))
                .get()
                .extracting(entity -> entity.score)
                .isEqualTo(10);
        store.close();

        JsonDataStore reopened = newStore(new TestScheduler(false));
        assertThat(reopened.repository(PlayerEntity.class).find(first.id()))
                .get()
                .extracting(entity -> entity.score)
                .isEqualTo(10);
        reopened.close();
    }

    @Test
    void transactionCommitWritesOnCommit() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        try (DataStore.Transaction transaction = store.transaction()) {
            repository.save(new PlayerEntity("Ada", "ada@example.com", 1));
            transaction.commit();
        }
        store.close();

        JsonDataStore reopened = newStore(new TestScheduler(false));
        assertThat(reopened.repository(PlayerEntity.class).count()).isEqualTo(1);
        reopened.close();
    }

    @Test
    void corruptFilesAreQuarantinedAndTheTableStartsEmpty() throws IOException {
        Files.writeString(directory.resolve("players.json"), "not json", StandardCharsets.UTF_8);
        JsonDataStore store = newStore(new TestScheduler(false));
        assertThat(store.repository(PlayerEntity.class).count()).isZero();
        try (var files = Files.list(directory)) {
            assertThat(files.map(path -> path.getFileName().toString()))
                    .anyMatch(name -> name.startsWith("players.json.corrupt-"));
        }
        store.close();
    }

    @Test
    void legacyArrayFilesAreUpgraded() throws IOException {
        Files.writeString(
                directory.resolve("players.json"),
                "[{\"id\":\"1\",\"name\":\"Ada\",\"email\":\"a@x\",\"score\":1}]",
                StandardCharsets.UTF_8);
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        assertThat(repository.find("1")).isPresent();
        repository.save(repository.find("1").orElseThrow());
        store.close();
        assertThat(Files.readString(directory.resolve("players.json")))
                .contains("\"version\":1")
                .contains("\"table\":\"players\"");
    }

    @Test
    void unknownColumnsSurviveARewrite() throws IOException {
        Files.writeString(
                directory.resolve("players.json"),
                "[{\"id\":\"1\",\"name\":\"Ada\",\"email\":\"a@x\",\"score\":1,\"legacy\":\"keep\"}]",
                StandardCharsets.UTF_8);
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        repository.save(repository.find("1").orElseThrow());
        store.close();
        assertThat(Files.readString(directory.resolve("players.json")))
                .contains("\"legacy\":\"keep\"");
    }

    @Test
    void flushTimesOutWhenTheWriterNeverRuns() {
        TestScheduler scheduler = new TestScheduler(true);
        JsonDataStore store =
                new JsonDataStore(directory, scheduler, LOGGER, Duration.ofMillis(20));
        store.repository(PlayerEntity.class);
        store.repository(PlayerEntity.class).save(new PlayerEntity("Ada", "a@x", 1));
        assertThatThrownBy(store::flush)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.DATA_TRANSACTION_TIMEOUT));
        store.close();
    }

    @Test
    void writeFailureSurfacesOnFlush() throws IOException {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        Files.createDirectory(directory.resolve("players.json"));
        repository.save(new PlayerEntity("Ada", "a@x", 1));
        assertThatThrownBy(store::flush)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.DATA_WRITE_FAILED));
        try {
            store.close();
        } catch (ZeroException expected) {
            // The deliberately broken table path keeps failing on close as well.
        }
    }

    @Test
    void sameDirectoryIsLocked() {
        JsonDataStore first = newStore(new TestScheduler(false));
        assertThatThrownBy(() -> newStore(new TestScheduler(false)))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.DATA_LOCKED));
        first.close();
    }

    @Test
    void repositoryCannotBeUsedAfterClose() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        store.close();
        assertThatThrownBy(repository::count)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.LIFECYCLE_CLOSED));
    }

    @Test
    void invalidEntitiesAreRejected() {
        JsonDataStore store = newStore(new TestScheduler(false));
        assertThatThrownBy(() -> store.repository(BadTableEntity.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.DATA_INVALID_ENTITY));
        assertThatThrownBy(() -> store.repository(BadColumnEntity.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.DATA_INVALID_ENTITY));
        store.close();
    }

    @Test
    void queryOperatorsFilterInMemory() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        PlayerEntity ada = repository.save(new PlayerEntity("Ada", "ada@example.com", 10));
        PlayerEntity grace = repository.save(new PlayerEntity("Grace", "grace@example.com", 30));
        PlayerEntity linus = repository.save(new PlayerEntity("Linus", "linus@example.com", 20));

        assertThat(repository.query(Query.where("score", Query.Op.GREATER, 10)))
                .extracting(PlayerEntity::name)
                .containsExactlyInAnyOrder("Grace", "Linus");
        assertThat(repository.query(Query.where("score", Query.Op.GREATER_OR_EQUAL, 20)))
                .extracting(PlayerEntity::name)
                .containsExactlyInAnyOrder("Grace", "Linus");
        assertThat(repository.query(Query.where("score", Query.Op.LESS, 20)))
                .extracting(PlayerEntity::name)
                .containsExactly("Ada");
        assertThat(repository.query(Query.where("score", Query.Op.LESS_OR_EQUAL, 20)))
                .extracting(PlayerEntity::name)
                .containsExactlyInAnyOrder("Ada", "Linus");
        assertThat(repository.query(Query.where("name", Query.Op.NOT_EQUAL, "Ada")))
                .extracting(PlayerEntity::name)
                .containsExactlyInAnyOrder("Grace", "Linus");
        assertThat(repository.query(Query.where("score", Query.Op.IN, List.of(10, 30))))
                .extracting(PlayerEntity::name)
                .containsExactlyInAnyOrder("Ada", "Grace");
        assertThat(repository.query(Query.where("id", Query.Op.IN, List.of(grace.id()))))
                .extracting(PlayerEntity::name)
                .containsExactly("Grace");
        assertThat(
                        repository.query(
                                Query.where("score", Query.Op.GREATER, 10)
                                        .and("score", Query.Op.LESS, 30)))
                .extracting(PlayerEntity::name)
                .containsExactly("Linus");
        assertThatThrownBy(() -> repository.query(Query.where("missing", 1)))
                .isInstanceOf(IllegalArgumentException.class);
        store.close();
    }

    @Test
    void repositoryConveniencesMatchTheSingleRowCalls() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);
        List<PlayerEntity> saved =
                repository.saveAll(
                        List.of(
                                new PlayerEntity("Ada", "ada@example.com", 10),
                                new PlayerEntity("Grace", "grace@example.com", 30)));
        assertThat(saved).hasSize(2);
        assertThat(repository.exists(saved.get(0).id())).isTrue();
        assertThat(repository.exists("missing")).isFalse();
        assertThat(repository.deleteAll(Query.where("score", Query.Op.GREATER, 20))).isEqualTo(1);
        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.deleteAll()).isEqualTo(1);
        assertThat(repository.count()).isZero();
        store.close();
    }

    @Test
    void transactionWithResultReturnsTheCallbackValue() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);

        PlayerEntity saved =
                store.transactionReturning(
                        transaction -> repository.save(new PlayerEntity("Ada", "a@x", 3)));

        assertThat(saved.id()).isNotBlank();
        assertThat(repository.find(saved.id())).isPresent();
        store.close();
    }

    @Test
    void transactionWithResultRollsBackWhenTheCallbackThrows() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);

        assertThatThrownBy(
                        () ->
                                store.transactionReturning(
                                        transaction -> {
                                            repository.save(new PlayerEntity("Ada", "a@x", 3));
                                            throw new IllegalStateException("boom");
                                        }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(repository.count()).isZero();
        store.close();
    }

    @Test
    void transactionsCanOpenATableForTheFirstTime() {
        JsonDataStore store = newStore(new TestScheduler(false));

        store.transaction(
                transaction -> {
                    Repository<Counter, Long> counters = store.repository(Counter.class);
                    counters.save(new Counter("opened"));
                });
        assertThat(store.repository(Counter.class).count()).isEqualTo(1);

        assertThatThrownBy(
                        () ->
                                store.transaction(
                                        transaction -> {
                                            store.repository(Counter.class)
                                                    .save(new Counter("rolled-back"));
                                            throw new IllegalStateException("boom");
                                        }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(store.repository(Counter.class).count()).isEqualTo(1);
        store.close();
    }

    @Test
    void transactionCallbackCommitsAndRollsBack() {
        JsonDataStore store = newStore(new TestScheduler(false));
        Repository<PlayerEntity, String> repository = store.repository(PlayerEntity.class);

        store.transaction(transaction -> repository.save(new PlayerEntity("Ada", "a@x", 1)));
        assertThat(repository.count()).isEqualTo(1);

        assertThatThrownBy(
                        () ->
                                store.transaction(
                                        transaction -> {
                                            repository.save(new PlayerEntity("Grace", "g@x", 2));
                                            throw new IllegalStateException("boom");
                                        }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(repository.count()).isEqualTo(1);
        store.close();
    }

    private JsonDataStore newStore(TestScheduler scheduler) {
        return new JsonDataStore(directory, scheduler, LOGGER, Duration.ofSeconds(2));
    }

    @Table("players")
    public static final class PlayerEntity extends Entity<String> {

        @Column("name")
        private String name;

        @Column(value = "email", unique = true)
        private String email;

        @Column("score")
        private int score;

        public PlayerEntity() {}

        PlayerEntity(String name, String email, int score) {
            this.name = name;
            this.email = email;
            this.score = score;
        }

        String name() {
            return name;
        }
    }

    @Table("counters")
    public static final class Counter extends Entity<Long> {

        @Column("label")
        private String label;

        public Counter() {}

        Counter(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }
    }

    public static final class BadTableEntity extends Entity<String> {}

    @Table("bad_columns")
    public static final class BadColumnEntity extends Entity<String> {

        @Column("value")
        private Object value;
    }

    /** A scheduler that either runs tasks inline or queues them for explicit draining. */
    static final class TestScheduler implements Scheduler {

        private final boolean deferred;
        private final List<Runnable> queued = new ArrayList<>();

        TestScheduler(boolean deferred) {
            this.deferred = deferred;
        }

        void runAll() {
            while (!queued.isEmpty()) {
                List<Runnable> batch = new ArrayList<>(queued);
                queued.clear();
                for (Runnable runnable : batch) {
                    runnable.run();
                }
            }
        }

        private TaskHandle schedule(Runnable action) {
            if (deferred) {
                queued.add(action);
            } else {
                action.run();
            }
            return new Handle();
        }

        @Override
        public TaskHandle runLater(Ticks delay, Runnable action) {
            return schedule(action);
        }

        @Override
        public TaskHandle runRepeating(Ticks delay, Ticks period, Consumer<TaskHandle> action) {
            return new Handle();
        }

        @Override
        public TaskHandle runAsync(Runnable action) {
            return schedule(action);
        }

        @Override
        public TaskHandle runAsyncRepeating(
                Ticks delay, Ticks period, Consumer<TaskHandle> action) {
            return new Handle();
        }

        @Override
        public TaskHandle sync(Runnable action) {
            return schedule(action);
        }

        private static final class Handle implements TaskHandle {

            private boolean cancelled;

            @Override
            public void cancel() {
                cancelled = true;
            }

            @Override
            public boolean isCancelled() {
                return cancelled;
            }
        }
    }
}
