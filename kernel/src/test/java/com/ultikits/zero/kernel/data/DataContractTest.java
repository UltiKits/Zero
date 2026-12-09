package com.ultikits.zero.kernel.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class DataContractTest {

    @Test
    void queriesComposeConditionsAndOrdering() {
        Query query = Query.where("name", "Ada").and("score", 10).orderBy("score", false);
        assertThat(query.conditions()).hasSize(2);
        assertThat(query.orders()).containsExactly(new Query.Order("score", false));
        assertThat(Query.all().conditions()).isEmpty();
        assertThatThrownBy(() -> Query.where("bad column", 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Query.all().orderBy("bad column"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void pagesExposeTheirWindow() {
        Page<String> page = new Page<>(List.of("a", "b"), 1, 2, 5);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.hasNext()).isTrue();
        assertThat(page.hasPrevious()).isTrue();
        assertThat(new Page<String>(List.of(), 2, 2, 5).hasNext()).isFalse();
        assertThatThrownBy(() -> new Page<String>(List.of(), -1, 2, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Page<String>(List.of(), 0, 0, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void entitiesCarryTypedIdentifiers() {
        Entity<String> stringEntity = new Entity<>() {};
        stringEntity.id("abc");
        assertThat(stringEntity.id()).isEqualTo("abc");
        assertThatThrownBy(() -> stringEntity.id(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void tableAndColumnAnnotationsAreRetained() throws NoSuchFieldException {
        assertThat(Sample.class.getAnnotation(Table.class).value()).isEqualTo("samples");
        Column column = Sample.class.getDeclaredField("name").getAnnotation(Column.class);
        assertThat(column).isNotNull();
        assertThat(column.value()).isEqualTo("name");
        assertThat(column.unique()).isTrue();
    }

    @Table("samples")
    static final class Sample {
        @Column(value = "name", unique = true)
        private String name;
    }
}
