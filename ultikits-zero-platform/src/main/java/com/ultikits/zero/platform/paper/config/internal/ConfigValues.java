package com.ultikits.zero.platform.paper.config.internal;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts YAML values to configuration field types and back. Kept separate from the binder so the
 * supported-type table stays in one place and both classes stay inside the file-length budget.
 */
final class ConfigValues {

    private static final Pattern COMPACT_DURATION =
            Pattern.compile("^(\\d+)(ms|s|m|h|d)$", Pattern.CASE_INSENSITIVE);

    private ConfigValues() {}

    static Object convert(Object raw, Type type) {
        if (type instanceof ParameterizedType parameterized) {
            Type rawType = parameterized.getRawType();
            if (!(rawType instanceof Class<?> clazz)) {
                throw new IllegalArgumentException(
                        "unsupported configuration type: " + type.getTypeName());
            }
            if (List.class.isAssignableFrom(clazz)
                    || Set.class.isAssignableFrom(clazz)
                    || clazz == Collection.class) {
                Type elementType = parameterized.getActualTypeArguments()[0];
                return convertCollection(raw, elementType, clazz);
            }
            throw new IllegalArgumentException(
                    "unsupported configuration type: " + type.getTypeName());
        }
        if (!(type instanceof Class<?> clazz)) {
            throw new IllegalArgumentException(
                    "unsupported configuration type: " + type.getTypeName());
        }
        if (List.class.isAssignableFrom(clazz)
                || Set.class.isAssignableFrom(clazz)
                || clazz == Collection.class) {
            return convertCollection(raw, String.class, clazz);
        }
        return convertScalar(raw, clazz);
    }

    private static Object convertCollection(Object raw, Type elementType, Class<?> collectionType) {
        if (!(raw instanceof Collection<?> values)) {
            throw new IllegalArgumentException("expected a list");
        }
        List<Object> converted = new ArrayList<>(values.size());
        for (Object element : values) {
            converted.add(convert(element, elementType));
        }
        if (Set.class.isAssignableFrom(collectionType)) {
            return Collections.unmodifiableSet(new LinkedHashSet<>(converted));
        }
        return List.copyOf(converted);
    }

    private static Object convertScalar(Object raw, Class<?> type) {
        if (type == String.class) {
            if (raw instanceof Collection<?> || raw instanceof Map<?, ?>) {
                throw new IllegalArgumentException("expected a string");
            }
            return String.valueOf(raw);
        }
        if (type == boolean.class || type == Boolean.class) {
            if (raw instanceof Boolean value) {
                return value;
            }
            String value = String.valueOf(raw).toLowerCase(Locale.ROOT);
            if (value.equals("true") || value.equals("yes") || value.equals("on")) {
                return true;
            }
            if (value.equals("false") || value.equals("no") || value.equals("off")) {
                return false;
            }
            throw new IllegalArgumentException("expected a boolean");
        }
        if (type == int.class || type == Integer.class) {
            return number(raw, Integer.MIN_VALUE, Integer.MAX_VALUE).intValue();
        }
        if (type == long.class || type == Long.class) {
            return number(raw, Long.MIN_VALUE, Long.MAX_VALUE).longValue();
        }
        if (type == double.class || type == Double.class) {
            return number(raw, -Double.MAX_VALUE, Double.MAX_VALUE).doubleValue();
        }
        if (type == float.class || type == Float.class) {
            return number(raw, -Double.MAX_VALUE, Double.MAX_VALUE).floatValue();
        }
        if (type == UUID.class) {
            try {
                return UUID.fromString(String.valueOf(raw).trim());
            } catch (IllegalArgumentException failure) {
                throw new IllegalArgumentException("expected a UUID");
            }
        }
        if (type == Duration.class) {
            return parseDuration(String.valueOf(raw));
        }
        if (type.isEnum()) {
            return enumValue(type, String.valueOf(raw));
        }
        throw new IllegalArgumentException(
                "unsupported configuration type: " + type.getSimpleName());
    }

    static Object normalizeValue(Object value) {
        if (value instanceof List<?> list) {
            List<Object> normalized = new ArrayList<>(list.size());
            for (Object element : list) {
                normalized.add(normalizeValue(element));
            }
            return normalized;
        }
        return value;
    }

    static String yamlValue(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Boolean || value instanceof Number) {
            return value.toString();
        }
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        if (value instanceof Duration duration) {
            return durationText(duration);
        }
        if (value instanceof Collection<?> collection) {
            List<String> values = new ArrayList<>(collection.size());
            for (Object element : collection) {
                values.add(yamlValue(element));
            }
            return "[" + String.join(", ", values) + "]";
        }
        String text = String.valueOf(value);
        if (text.isEmpty()
                || !text.equals(text.trim())
                || text.matches(".*[:#\\[\\]{}\"'&*!|>%@`].*")) {
            return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
        }
        return text;
    }

    static String durationText(Duration duration) {
        try {
            long millis = duration.toMillis();
            if (millis == 0) {
                return "0s";
            }
            if (millis < 0) {
                return duration.toString();
            }
            if (millis % 86_400_000L == 0) {
                return (millis / 86_400_000L) + "d";
            }
            if (millis % 3_600_000L == 0) {
                return (millis / 3_600_000L) + "h";
            }
            if (millis % 60_000L == 0) {
                return (millis / 60_000L) + "m";
            }
            if (millis % 1_000L == 0) {
                return (millis / 1_000L) + "s";
            }
            return millis + "ms";
        } catch (ArithmeticException overflow) {
            return duration.toString();
        }
    }

    private static Duration parseDuration(String value) {
        String text = value.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("expected a duration");
        }
        Matcher matcher = COMPACT_DURATION.matcher(text);
        if (matcher.matches()) {
            long amount;
            try {
                amount = Long.parseLong(matcher.group(1));
                return switch (matcher.group(2).toLowerCase(Locale.ROOT)) {
                    case "ms" -> Duration.ofMillis(amount);
                    case "s" -> Duration.ofSeconds(amount);
                    case "m" -> Duration.ofMinutes(amount);
                    case "h" -> Duration.ofHours(amount);
                    case "d" -> Duration.ofDays(amount);
                    default -> throw new IllegalArgumentException("expected a duration");
                };
            } catch (ArithmeticException | NumberFormatException failure) {
                throw new IllegalArgumentException("expected a duration like 30s, 5m or PT30S");
            }
        }
        try {
            return Duration.parse(text);
        } catch (DateTimeParseException failure) {
            throw new IllegalArgumentException("expected a duration like 30s, 5m or PT30S");
        }
    }

    private static Number number(Object raw, double min, double max) {
        Number value;
        if (raw instanceof Number number) {
            value = number;
        } else {
            try {
                value = Double.parseDouble(String.valueOf(raw));
            } catch (NumberFormatException failure) {
                throw new IllegalArgumentException("expected a number");
            }
        }
        double asDouble = value.doubleValue();
        if (asDouble < min || asDouble > max) {
            throw new IllegalArgumentException("number is out of range");
        }
        return value;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(Class<?> type, String value) {
        for (Object constant : ((Class<? extends Enum>) type).getEnumConstants()) {
            if (((Enum) constant).name().equalsIgnoreCase(value)) {
                return constant;
            }
        }
        throw new IllegalArgumentException(
                "expected one of " + java.util.Arrays.toString(type.getEnumConstants()));
    }
}
