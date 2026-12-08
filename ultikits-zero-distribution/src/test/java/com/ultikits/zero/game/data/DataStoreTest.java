package com.ultikits.zero.game.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataStoreTest {

    @TempDir Path directory;

    @Test
    void persistsAndReloadsEntities() throws IOException {
        DataStore store = new DataStore(directory, PlayerEntity.class);
        Repository<PlayerEntity> repository = store.repository(PlayerEntity.class);
        PlayerEntity player = repository.save(new PlayerEntity("Ada", "ada@example.com", 3));

        assertThat(player.id()).isNotBlank();
        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.find(player.id())).isPresent();
        assertThat(Files.readString(directory.resolve("players.json"), StandardCharsets.UTF_8))
                .contains("ada@example.com");
        store.close();

        DataStore reopened = new DataStore(directory, PlayerEntity.class);
        PlayerEntity loaded =
                reopened.repository(PlayerEntity.class).find(player.id()).orElseThrow();
        assertThat(loaded.name()).isEqualTo("Ada");
        assertThat(loaded.email()).isEqualTo("ada@example.com");
        assertThat(loaded.score()).isEqualTo(3);
        reopened.close();
    }

    @Test
    void queriesAndPages() {
        DataStore store = new DataStore(directory, PlayerEntity.class);
        Repository<PlayerEntity> repository = store.repository(PlayerEntity.class);
        for (int index = 0; index < 5; index++) {
            repository.save(new PlayerEntity("Ada", "ada" + index + "@example.com", index));
        }
        repository.save(new PlayerEntity("Grace", "grace@example.com", 9));

        List<PlayerEntity> adas = repository.query(Query.where("name", "Ada"));
        assertThat(adas).hasSize(5);

        Page<PlayerEntity> page = repository.page(0, 2);
        assertThat(page.content()).hasSize(2);
        assertThat(page.total()).isEqualTo(6);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.hasNext()).isTrue();
        assertThat(page.hasPrevious()).isFalse();
        assertThat(repository.page(2, 2).content()).hasSize(2);
        assertThat(repository.page(3, 2).content()).isEmpty();
        store.close();
    }

    @Test
    void uniqueColumnsRejectDuplicates() {
        DataStore store = new DataStore(directory, PlayerEntity.class);
        Repository<PlayerEntity> repository = store.repository(PlayerEntity.class);
        repository.save(new PlayerEntity("Ada", "same@example.com", 1));

        assertThatThrownBy(() -> repository.save(new PlayerEntity("Grace", "same@example.com", 2)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
        store.close();
    }

    @Test
    void deleteRemovesAndPersists() {
        DataStore store = new DataStore(directory, PlayerEntity.class);
        Repository<PlayerEntity> repository = store.repository(PlayerEntity.class);
        PlayerEntity player = repository.save(new PlayerEntity("Ada", "ada@example.com", 1));
        assertThat(repository.delete(player.id())).isTrue();
        assertThat(repository.delete(player.id())).isFalse();
        assertThat(repository.count()).isZero();
        store.close();
    }

    @Test
    void transactionRollbackRestoresMemoryAndDisk() {
        DataStore store = new DataStore(directory, PlayerEntity.class);
        Repository<PlayerEntity> repository = store.repository(PlayerEntity.class);
        PlayerEntity first = repository.save(new PlayerEntity("Ada", "ada@example.com", 1));

        DataStore.Transaction transaction = store.transaction();
        repository.save(new PlayerEntity("Grace", "grace@example.com", 2));
        assertThat(repository.count()).isEqualTo(2);
        transaction.rollback();
        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.find(first.id())).isPresent();
        store.close();

        DataStore reopened = new DataStore(directory, PlayerEntity.class);
        assertThat(reopened.repository(PlayerEntity.class).count()).isEqualTo(1);
        reopened.close();
    }

    @Test
    void transactionCommitWritesOnCommit() {
        DataStore store = new DataStore(directory, PlayerEntity.class);
        Repository<PlayerEntity> repository = store.repository(PlayerEntity.class);
        try (DataStore.Transaction transaction = store.transaction()) {
            repository.save(new PlayerEntity("Ada", "ada@example.com", 1));
            transaction.commit();
        }
        store.close();

        DataStore reopened = new DataStore(directory, PlayerEntity.class);
        assertThat(reopened.repository(PlayerEntity.class).count()).isEqualTo(1);
        reopened.close();
    }

    @Test
    void corruptFilesAreQuarantined() throws IOException {
        Files.writeString(directory.resolve("players.json"), "not json", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> new DataStore(directory, PlayerEntity.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.DATA_CORRUPT));
        try (var files = Files.list(directory)) {
            assertThat(files.map(path -> path.getFileName().toString()))
                    .anyMatch(name -> name.startsWith("players.json.corrupt-"));
        }
    }

    @Test
    void invalidEntitiesAreRejected() {
        assertThatThrownBy(() -> new DataStore(directory, BadTableEntity.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.DATA_INVALID_TABLE));
        assertThatThrownBy(() -> new DataStore(directory, BadColumnEntity.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.DATA_INVALID_ENTITY));
    }

    @Test
    void repositoriesCannotBeUsedAfterClose() {
        DataStore store = new DataStore(directory, PlayerEntity.class);
        store.close();
        assertThatThrownBy(() -> store.repository(PlayerEntity.class))
                .isInstanceOf(IllegalStateException.class);
    }

    @Table("players")
    public static final class PlayerEntity extends Entity {

        @Column private String name;

        @Column(value = "email", unique = true, key = true)
        private String email;

        @Column private int score;

        public PlayerEntity() {}

        PlayerEntity(String name, String email, int score) {
            this.name = name;
            this.email = email;
            this.score = score;
        }

        String name() {
            return name;
        }

        String email() {
            return email;
        }

        int score() {
            return score;
        }
    }

    @Table("Bad Name")
    public static final class BadTableEntity extends Entity {}

    @Table("bad_columns")
    public static final class BadColumnEntity extends Entity {

        @Column private Object value;
    }
}
