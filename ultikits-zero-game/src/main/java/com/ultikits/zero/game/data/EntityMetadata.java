package com.ultikits.zero.game.data;

import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Validated reflection metadata for one entity type. */
final class EntityMetadata<T extends Entity> {

    private static final Pattern TABLE = Pattern.compile("[a-z0-9_]+");
    private static final Pattern COLUMN = Pattern.compile("[A-Za-z0-9_-]+");

    private final Class<T> type;
    private final String table;
    private final Constructor<T> constructor;
    private final List<Binding> bindings;
    private final Map<String, Binding> byColumn;

    private EntityMetadata(
            Class<T> type, String table, Constructor<T> constructor, List<Binding> bindings) {
        this.type = type;
        this.table = table;
        this.constructor = constructor;
        this.bindings = List.copyOf(bindings);
        Map<String, Binding> columns = new LinkedHashMap<>();
        for (Binding binding : bindings) {
            columns.put(binding.column(), binding);
        }
        this.byColumn = Map.copyOf(columns);
    }

    static <T extends Entity> EntityMetadata<T> of(Class<T> type) {
        Objects.requireNonNull(type, "type");
        Table table = type.getAnnotation(Table.class);
        if (table == null) {
            throw invalid(type, "missing @Table");
        }
        if (!TABLE.matcher(table.value()).matches()) {
            throw new ZeroException(
                    ErrorCode.DATA_INVALID_TABLE,
                    "invalid table name on " + type.getName() + ": " + table.value());
        }
        if (!Modifier.isPublic(type.getModifiers())
                || Modifier.isAbstract(type.getModifiers())
                || type.isInterface()) {
            throw invalid(type, "entities must be public, concrete classes");
        }
        Constructor<T> constructor;
        try {
            constructor = type.getDeclaredConstructor();
        } catch (NoSuchMethodException failure) {
            throw invalid(type, "missing a no-argument constructor");
        }
        if (!Modifier.isPublic(constructor.getModifiers())) {
            throw invalid(type, "the no-argument constructor must be public");
        }

        List<Binding> bindings = new ArrayList<>();
        int keys = 0;
        for (Class<?> current = type;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                Column column = field.getAnnotation(Column.class);
                if (column == null) {
                    continue;
                }
                if (Modifier.isStatic(field.getModifiers())
                        || Modifier.isTransient(field.getModifiers())) {
                    throw invalid(
                            type, "@Column must not be static or transient: " + field.getName());
                }
                String name = column.value().isBlank() ? field.getName() : column.value().trim();
                if (!COLUMN.matcher(name).matches()) {
                    throw invalid(type, "invalid column name: " + name);
                }
                if (!supported(field.getType())) {
                    throw invalid(
                            type, "unsupported column type: " + field.getType().getSimpleName());
                }
                field.setAccessible(true);
                Binding binding =
                        new Binding(
                                field,
                                name,
                                column.unique() || column.key(),
                                column.key(),
                                field.getType());
                bindings.add(binding);
                if (column.key()) {
                    keys++;
                }
            }
        }
        if (keys > 1) {
            throw invalid(type, "at most one @Column may be the key");
        }
        Map<String, Binding> unique = new LinkedHashMap<>();
        for (Binding binding : bindings) {
            if (unique.putIfAbsent(binding.column(), binding) != null) {
                throw invalid(type, "duplicate column: " + binding.column());
            }
        }
        return new EntityMetadata<>(type, table.value(), constructor, bindings);
    }

    private static boolean supported(Class<?> type) {
        return type == String.class
                || type == boolean.class
                || type == Boolean.class
                || type == int.class
                || type == Integer.class
                || type == long.class
                || type == Long.class
                || type == double.class
                || type == Double.class
                || type == float.class
                || type == Float.class
                || type == UUID.class
                || type == List.class
                || type.isEnum();
    }

    private static ZeroException invalid(Class<?> type, String message) {
        return new ZeroException(
                ErrorCode.DATA_INVALID_ENTITY, "invalid entity " + type.getName() + ": " + message);
    }

    Class<T> type() {
        return type;
    }

    String table() {
        return table;
    }

    T newEntity() {
        try {
            return constructor.newInstance();
        } catch (ReflectiveOperationException failure) {
            throw new ZeroException(
                    ErrorCode.DATA_INVALID_ENTITY, "cannot create " + type.getName(), failure);
        }
    }

    Map<String, Object> toMap(T entity) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", entity.id());
        for (Binding binding : bindings) {
            map.put(binding.column(), normalize(value(binding, entity)));
        }
        return map;
    }

    T fromMap(Map<?, ?> map) {
        T entity = newEntity();
        Object id = map.get("id");
        if (!(id instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException("entity snapshot has no id");
        }
        entity.id(text);
        for (Binding binding : bindings) {
            if (map.containsKey(binding.column())) {
                set(binding, entity, convert(map.get(binding.column()), binding.type()));
            }
        }
        return entity;
    }

    boolean matches(T entity, Query query) {
        for (Query.Condition condition : query.conditions()) {
            Object expected;
            Object actual;
            if (condition.column().equals("id")) {
                expected = condition.value();
                actual = entity.id();
            } else {
                Binding binding = byColumn.get(condition.column());
                if (binding == null) {
                    throw new IllegalArgumentException("unknown column: " + condition.column());
                }
                try {
                    expected = convert(condition.value(), binding.type());
                } catch (IllegalArgumentException failure) {
                    return false;
                }
                actual = value(binding, entity);
            }
            if (!Objects.equals(actual, expected)) {
                return false;
            }
        }
        return true;
    }

    boolean uniqueConflict(T entity, Iterable<T> others) {
        for (Binding binding : bindings) {
            if (!binding.unique()) {
                continue;
            }
            Object value = value(binding, entity);
            if (value == null) {
                continue;
            }
            for (T other : others) {
                if (other == entity || Objects.equals(other.id(), entity.id())) {
                    continue;
                }
                if (Objects.equals(value, value(binding, other))) {
                    return true;
                }
            }
        }
        return false;
    }

    String describeUniqueConflict(T entity) {
        for (Binding binding : bindings) {
            if (!binding.unique()) {
                continue;
            }
            Object value = value(binding, entity);
            if (value != null) {
                return binding.column();
            }
        }
        return "unique";
    }

    private static Object value(Binding binding, Object entity) {
        try {
            return binding.field().get(entity);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("cannot read " + binding.field(), failure);
        }
    }

    private static void set(Binding binding, Object entity, Object value) {
        try {
            binding.field().set(entity, value);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("cannot write " + binding.field(), failure);
        }
    }

    private static Object normalize(Object value) {
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        if (value instanceof UUID uuid) {
            return uuid.toString();
        }
        if (value instanceof List<?> list) {
            List<String> values = new ArrayList<>(list.size());
            for (Object element : list) {
                values.add(String.valueOf(element));
            }
            return values;
        }
        return value;
    }

    private static Object convert(Object raw, Class<?> target) {
        if (raw == null) {
            if (target.isPrimitive()) {
                throw new IllegalArgumentException("null is not allowed for " + target);
            }
            return null;
        }
        if (target == String.class) {
            if (raw instanceof Map<?, ?> || raw instanceof List<?>) {
                throw new IllegalArgumentException("expected a string");
            }
            return String.valueOf(raw);
        }
        if (target == boolean.class || target == Boolean.class) {
            if (raw instanceof Boolean value) {
                return value;
            }
            String text = String.valueOf(raw).toLowerCase(java.util.Locale.ROOT);
            if (text.equals("true") || text.equals("yes") || text.equals("on")) {
                return true;
            }
            if (text.equals("false") || text.equals("no") || text.equals("off")) {
                return false;
            }
            throw new IllegalArgumentException("expected a boolean");
        }
        if (target == int.class || target == Integer.class) {
            return number(raw).intValue();
        }
        if (target == long.class || target == Long.class) {
            return number(raw).longValue();
        }
        if (target == double.class || target == Double.class) {
            return number(raw).doubleValue();
        }
        if (target == float.class || target == Float.class) {
            return number(raw).floatValue();
        }
        if (target == UUID.class) {
            return UUID.fromString(String.valueOf(raw));
        }
        if (target == List.class) {
            if (!(raw instanceof List<?> list)) {
                throw new IllegalArgumentException("expected a list");
            }
            List<String> values = new ArrayList<>(list.size());
            for (Object element : list) {
                values.add(String.valueOf(element));
            }
            return List.copyOf(values);
        }
        if (target.isEnum()) {
            return enumValue(target, String.valueOf(raw));
        }
        throw new IllegalArgumentException("unsupported type: " + target.getSimpleName());
    }

    private static Number number(Object raw) {
        if (raw instanceof Number number) {
            return number;
        }
        try {
            return Double.valueOf(String.valueOf(raw));
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("expected a number");
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(Class<?> target, String value) {
        for (Object constant : ((Class<? extends Enum>) target).getEnumConstants()) {
            if (((Enum) constant).name().equalsIgnoreCase(value)) {
                return constant;
            }
        }
        throw new IllegalArgumentException("unknown enum value: " + value);
    }

    private record Binding(
            Field field, String column, boolean unique, boolean key, Class<?> type) {}
}
