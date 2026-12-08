package com.ultikits.zero.game.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An immutable equality filter over entity columns. Compose conditions with {@link #and(String,
 * Object)}; the store evaluates them against the in-memory snapshot.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public final class Query {

    private static final Pattern COLUMN = Pattern.compile("[A-Za-z0-9_-]+");

    private final List<Condition> conditions;

    private Query(List<Condition> conditions) {
        this.conditions = List.copyOf(conditions);
    }

    public static Query all() {
        return new Query(List.of());
    }

    public static Query where(String column, Object value) {
        return all().and(column, value);
    }

    public Query and(String column, Object value) {
        Objects.requireNonNull(column, "column");
        if (!COLUMN.matcher(column).matches()) {
            throw new IllegalArgumentException("invalid column: " + column);
        }
        List<Condition> next = new ArrayList<>(conditions);
        next.add(new Condition(column, value));
        return new Query(next);
    }

    public List<Condition> conditions() {
        return conditions;
    }

    /** One equality condition. */
    public record Condition(String column, Object value) {}
}
