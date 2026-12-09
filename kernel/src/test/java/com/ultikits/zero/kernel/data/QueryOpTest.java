package com.ultikits.zero.kernel.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class QueryOpTest {

    @Test
    void conditionsCarryTheirOperator() {
        Query query =
                Query.where("score", Query.Op.GREATER, 10)
                        .and("name", Query.Op.NOT_EQUAL, "Ada")
                        .and("tier", Query.Op.IN, List.of("gold", "silver"));

        assertThat(query.conditions()).hasSize(3);
        assertThat(query.conditions().get(0).op()).isEqualTo(Query.Op.GREATER);
        assertThat(query.conditions().get(1).op()).isEqualTo(Query.Op.NOT_EQUAL);
        assertThat(query.conditions().get(2).op()).isEqualTo(Query.Op.IN);
        assertThat(query.conditions().get(2).value()).isEqualTo(List.of("gold", "silver"));
    }

    @Test
    void equalityIsTheDefaultOperator() {
        Query query = Query.where("name", "Ada");
        assertThat(query.conditions().get(0).op()).isEqualTo(Query.Op.EQUAL);
        assertThat(new Query.Condition("name", "Ada").op()).isEqualTo(Query.Op.EQUAL);
    }

    @Test
    void inNeedsANonEmptyCollectionOfNonNullValues() {
        assertThatThrownBy(() -> Query.where("tier", Query.Op.IN, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Query.where("tier", Query.Op.IN, "gold"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                Query.where(
                                        "tier", Query.Op.IN, java.util.Arrays.asList("gold", null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void orderingOperatorsNeedAValue() {
        assertThatThrownBy(() -> Query.where("score", Query.Op.GREATER, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Query.where("score", Query.Op.LESS_OR_EQUAL, null))
                .isInstanceOf(NullPointerException.class);
        assertThat(Query.where("score", Query.Op.EQUAL, null).conditions()).hasSize(1);
    }

    @Test
    void operatorsRejectNull() {
        assertThatThrownBy(() -> Query.all().and("score", null, 1))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void theWindowIsValidatedAndPreservedByFurtherComposition() {
        Query query = Query.where("name", "Ada").offset(5).limit(10).orderBy("score");
        assertThat(query.offset()).isEqualTo(5);
        assertThat(query.limit()).hasValue(10);
        assertThat(query.and("tier", "gold").offset()).isEqualTo(5);
        assertThat(query.and("tier", "gold").limit()).hasValue(10);
        assertThat(query.orderByDesc("tier").offset()).isEqualTo(5);
        assertThatThrownBy(() -> Query.all().offset(-1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Query.all().limit(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void likeNeedsANonEmptyStringPattern() {
        assertThat(Query.where("name", Query.Op.LIKE, "A%").conditions()).hasSize(1);
        assertThatThrownBy(() -> Query.where("name", Query.Op.LIKE, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Query.where("name", Query.Op.LIKE, ""))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
