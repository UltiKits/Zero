package com.ultikits.zero.platform.paper.config.internal;

import com.ultikits.zero.kernel.config.spi.ConfigConverter;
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
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;

/**
 * Converts YAML values to configuration field types and back. Built-in scalars are handled here;
 * application types go through a registered {@link ConfigConverter}, which also applies to the
 * elements of a collection.
 */
final class ConfigValues {

    private static final Pattern COMPACT_DURATION =
            Pattern.compile("^(\\d+)(ms|s|m|h|d)$", Pattern.CASE_INSENSITIVE);

    private ConfigValues() {}

    static Object convert(Object raw, Type type) {
        return convert(raw, type, Map.of());
    }

    static Object convert(Object raw, Type type, Map<Class<?>, ConfigConverter<?>> converters) {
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
                return convertCollection(raw, elementType, clazz, converters);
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
            return convertCollection(raw, String.class, clazz, converters);
        }
        return convertScalar(raw, clazz, converters);
    }

    private static Object convertCollection(
            Object raw,
            Type elementType,
            Class<?> collectionType,
            Map<Class<?>, ConfigConverter<?>> converters) {
        if (!(raw instanceof Collection<?> values)) {
            throw new IllegalArgumentException("expected a list");
        }
        List<Object> converted = new ArrayList<>(values.size());
        for (Object element : values) {
            converted.add(convert(element, elementType, converters));
        }
        if (Set.class.isAssignableFrom(collectionType)) {
            return Collections.unmodifiableSet(new LinkedHashSet<>(converted));
        }
        return List.copyOf(converted);
    }

    private static Object convertScalar(
            Object raw, Class<?> type, Map<Class<?>, ConfigConverter<?>> converters) {
        ConfigConverter<?> custom = converters.get(type);
        if (custom != null) {
            Object value = custom.read(raw);
            if (value == null) {
                throw new IllegalArgumentException(
                        "converter for " + type.getSimpleName() + " returned null");
            }
            return value;
        }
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
        if (type == Material.class) {
            Material material = Material.matchMaterial(String.valueOf(raw).trim());
            if (material == null) {
                throw new IllegalArgumentException("unknown material: " + raw);
            }
            return material;
        }
        if (type == NamespacedKey.class) {
            NamespacedKey key = NamespacedKey.fromString(String.valueOf(raw).trim());
            if (key == null) {
                throw new IllegalArgumentException("expected a namespaced key");
            }
            return key;
        }
        if (type == World.class) {
            World world = Bukkit.getWorld(String.valueOf(raw).trim());
            if (world == null) {
                throw new IllegalArgumentException("unknown world: " + raw);
            }
            return world;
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
        return yamlValue(value, Map.of());
    }

    static String yamlValue(Object value, Map<Class<?>, ConfigConverter<?>> converters) {
        if (value == null) {
            return "null";
        }
        ConfigConverter<?> custom = converters.get(value.getClass());
        if (custom != null) {
            @SuppressWarnings("unchecked")
            Object written = ((ConfigConverter<Object>) custom).write(value);
            if (written == null) {
                return "null";
            }
            if (!(written instanceof String
                    || written instanceof Boolean
                    || written instanceof Number
                    || written instanceof Collection<?>)) {
                throw new IllegalArgumentException(
                        "converter for "
                                + value.getClass().getSimpleName()
                                + " returned an unsupported value: "
                                + written.getClass().getSimpleName());
            }
            return yamlValue(written, converters);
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
        if (value instanceof Material material) {
            return material.name();
        }
        if (value instanceof NamespacedKey key) {
            return key.toString();
        }
        if (value instanceof World world) {
            return world.getName();
        }
        if (value instanceof Collection<?> collection) {
            List<String> values = new ArrayList<>(collection.size());
            for (Object element : collection) {
                values.add(yamlValue(element, converters));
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
