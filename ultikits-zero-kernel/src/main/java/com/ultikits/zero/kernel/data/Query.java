package com.ultikits.zero.kernel.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An immutable filter and ordering over entity columns. Equality conditions are evaluated by the
 * store's in-memory index; every other operator and ordering clause is evaluated in memory.
 *
 * <p>Compose conditions with {@link #and(String, Object)} or {@link #and(String, Op, Object)} and
 * ordering clauses with {@link #orderBy(String)} or {@link #orderBy(String, boolean)}. Conditions
 * are combined with logical AND; there is no OR or grouping.
 *
 * <p>Comparison rules for the ordering operators: numbers compare numerically, strings
 * lexicographically and enums by constant name; a stored {@code null} never matches an ordering
 * operator. {@link Op#IN} requires a non-empty collection and matches when any element equals the
 * stored value.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public final class Query {

    private static final Pattern COLUMN = Pattern.compile("[A-Za-z0-9_-]+");

    private final List<Condition> conditions;
    private final List<Order> orders;

    private Query(List<Condition> conditions, List<Order> orders) {
        this.conditions = List.copyOf(conditions);
        this.orders = List.copyOf(orders);
    }

    /** A query with no filter and no ordering. */
    public static Query all() {
        return new Query(List.of(), List.of());
    }

    /** A query with one equality condition. */
    public static Query where(String column, Object value) {
        return all().and(column, value);
    }

    /**
     * A query with one condition using an explicit operator.
     *
     * @since 0.2.0
     */
    public static Query where(String column, Op op, Object value) {
        return all().and(column, op, value);
    }

    /** Adds an equality condition; conditions are combined with logical AND. */
    public Query and(String column, Object value) {
        return and(column, Op.EQUAL, value);
    }

    /**
     * Adds a condition using an explicit operator; conditions are combined with logical AND.
     *
     * @param column the column name, or {@code id} for the identifier
     * @param op the comparison operator
     * @param value the compared value; {@link Op#IN} takes a collection
     * @return a new query with the condition appended
     * @throws IllegalArgumentException when the column, operator or value shape is invalid
     * @since 0.2.0
     */
    public Query and(String column, Op op, Object value) {
        Objects.requireNonNull(column, "column");
        if (!COLUMN.matcher(column).matches()) {
            throw new IllegalArgumentException("invalid column: " + column);
        }
        List<Condition> next = new ArrayList<>(conditions);
        next.add(new Condition(column, op, value));
        return new Query(next, orders);
    }

    /** Orders ascending by a column; the first ordering clause has the highest precedence. */
    public Query orderBy(String column) {
        return orderBy(column, true);
    }

    /**
     * Orders descending by a column; the first ordering clause has the highest precedence.
     *
     * @param column the column name, or {@code id} for the identifier
     * @return a new query with the ordering clause appended
     * @since 0.3.0
     */
    public Query orderByDesc(String column) {
        return orderBy(column, false);
    }

    /** Orders by a column; the first ordering clause has the highest precedence. */
    public Query orderBy(String column, boolean ascending) {
        Objects.requireNonNull(column, "column");
        if (!COLUMN.matcher(column).matches()) {
            throw new IllegalArgumentException("invalid column: " + column);
        }
        List<Order> next = new ArrayList<>(orders);
        next.add(new Order(column, ascending));
        return new Query(conditions, next);
    }

    /** The conditions, in declaration order. */
    public List<Condition> conditions() {
        return conditions;
    }

    /** The ordering clauses, in declaration order. */
    public List<Order> orders() {
        return orders;
    }

    /** A comparison operator. */
    public enum Op {

        /** Stored value equals the compared value. */
        EQUAL,

        /** Stored value differs from the compared value. */
        NOT_EQUAL,

        /** Stored value is greater than the compared value. */
        GREATER,

        /** Stored value is greater than or equal to the compared value. */
        GREATER_OR_EQUAL,

        /** Stored value is less than the compared value. */
        LESS,

        /** Stored value is less than or equal to the compared value. */
        LESS_OR_EQUAL,

        /** Stored value equals one element of the compared collection. */
        IN
    }

    /** One condition. */
    public record Condition(String column, Op op, Object value) {

        public Condition {
            Objects.requireNonNull(column, "column");
            Objects.requireNonNull(op, "op");
            if (op == Op.IN) {
                if (!(value instanceof Collection<?> values) || values.isEmpty()) {
                    throw new IllegalArgumentException("IN needs a non-empty collection");
                }
                for (Object element : values) {
                    if (element == null) {
                        throw new IllegalArgumentException("IN values must not contain null");
                    }
                }
            } else if (op != Op.EQUAL) {
                Objects.requireNonNull(value, op + " needs a value");
            }
        }

        /** An equality condition; kept for source compatibility with the 0.1.0 shape. */
        public Condition(String column, Object value) {
            this(column, Op.EQUAL, value);
        }
    }

    /** One ordering clause. */
    public record Order(String column, boolean ascending) {

        public Order {
            Objects.requireNonNull(column, "column");
        }
    }
}
