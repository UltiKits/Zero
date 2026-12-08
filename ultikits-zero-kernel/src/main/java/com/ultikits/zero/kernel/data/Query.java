package com.ultikits.zero.kernel.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.regex.Pattern;

/**
 * An immutable filter, ordering and result window over entity columns. Equality conditions are
 * evaluated by the store's in-memory index; every other operator, ordering clause and the window
 * are evaluated in memory.
 *
 * <p>Compose conditions with {@link #and(String, Object)} or {@link #and(String, Op, Object)},
 * ordering clauses with {@link #orderBy(String)} or {@link #orderBy(String, boolean)}, and the
 * result window with {@link #offset(int)} and {@link #limit(int)}. Conditions are combined with
 * logical AND; there is no OR or grouping.
 *
 * <p>Comparison rules for the ordering operators: numbers compare numerically, strings
 * lexicographically and enums by constant name; a stored {@code null} never matches an ordering
 * operator. {@link Op#IN} requires a non-empty collection and matches when any element equals the
 * stored value. {@link Op#LIKE} compares only string columns, case-insensitively, using {@code %}
 * as an arbitrary sequence and {@code _} as a single character; there is no escape character.
 *
 * <p>The window is applied after filtering and ordering: {@link #offset(int)} skips that many
 * matches and {@link #limit(int)} keeps at most that many. {@code Repository.page} then pages
 * inside the window, and {@code Repository.count(Query)} ignores the window.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public final class Query {

    private static final Pattern COLUMN = Pattern.compile("[A-Za-z0-9_-]+");

    private final List<Condition> conditions;
    private final List<Order> orders;
    private final int offset;
    private final OptionalInt limit;

    private Query(List<Condition> conditions, List<Order> orders, int offset, OptionalInt limit) {
        this.conditions = List.copyOf(conditions);
        this.orders = List.copyOf(orders);
        this.offset = offset;
        this.limit = limit;
    }

    /** A query with no filter, no ordering and no window. */
    public static Query all() {
        return new Query(List.of(), List.of(), 0, OptionalInt.empty());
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
     * @param value the compared value; {@link Op#IN} takes a collection and {@link Op#LIKE} a
     *     string pattern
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
        return new Query(next, orders, offset, limit);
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
        return new Query(conditions, next, offset, limit);
    }

    /**
     * Skips the first {@code offset} matching rows after filtering and ordering.
     *
     * @param offset the number of rows to skip, zero or greater
     * @return a new query with this offset
     * @throws IllegalArgumentException when the offset is negative
     * @since 0.4.0
     */
    public Query offset(int offset) {
        if (offset < 0) {
            throw new IllegalArgumentException("offset must not be negative");
        }
        return new Query(conditions, orders, offset, limit);
    }

    /**
     * Keeps at most {@code limit} matching rows after the offset.
     *
     * @param limit the maximum number of rows, positive
     * @return a new query with this limit
     * @throws IllegalArgumentException when the limit is not positive
     * @since 0.4.0
     */
    public Query limit(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive");
        }
        return new Query(conditions, orders, offset, OptionalInt.of(limit));
    }

    /** The conditions, in declaration order. */
    public List<Condition> conditions() {
        return conditions;
    }

    /** The ordering clauses, in declaration order. */
    public List<Order> orders() {
        return orders;
    }

    /**
     * The number of matching rows skipped after filtering and ordering.
     *
     * @return the offset, zero when none was set
     * @since 0.4.0
     */
    public int offset() {
        return offset;
    }

    /**
     * The maximum number of matching rows after the offset.
     *
     * @return the limit, or an empty optional when every match is returned
     * @since 0.4.0
     */
    public OptionalInt limit() {
        return limit;
    }

    /**
     * A comparison operator.
     *
     * @since 0.1.0
     */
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
        IN,

        /**
         * Stored string matches the pattern case-insensitively; {@code %} matches any sequence and
         * {@code _} matches one character.
         *
         * @since 0.4.0
         */
        LIKE
    }

    /**
     * One condition.
     *
     * @since 0.1.0
     */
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
            } else if (op == Op.LIKE) {
                if (!(value instanceof String pattern)) {
                    throw new IllegalArgumentException("LIKE needs a string pattern");
                }
                if (pattern.isEmpty()) {
                    throw new IllegalArgumentException("LIKE needs a non-empty pattern");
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
