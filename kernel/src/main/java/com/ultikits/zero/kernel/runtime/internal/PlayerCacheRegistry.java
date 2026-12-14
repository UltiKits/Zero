package com.ultikits.zero.kernel.runtime.internal;

import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.PlayerCache;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Validates {@link PlayerCache} fields and removes a quitting player's entries from them. Scanned
 * once after component instantiation; purges run on the server thread from the quit listener.
 */
public final class PlayerCacheRegistry {

    private static final String PREFIX = "[UltiKits Zero] ";

    private final List<Binding> bindings;

    private PlayerCacheRegistry(List<Binding> bindings) {
        this.bindings = List.copyOf(bindings);
    }

    /**
     * Scans the given component instances, appends every invalid declaration to the diagnostics and
     * returns the registry of valid bindings.
     */
    public static PlayerCacheRegistry create(Iterable<?> instances, Diagnostics diagnostics) {
        Objects.requireNonNull(instances, "instances");
        Objects.requireNonNull(diagnostics, "diagnostics");
        List<Binding> bindings = new ArrayList<>();
        for (Object instance : instances) {
            scan(instance, diagnostics, bindings);
        }
        return new PlayerCacheRegistry(bindings);
    }

    private static void scan(Object instance, Diagnostics diagnostics, List<Binding> bindings) {
        for (Class<?> current = instance.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (!field.isAnnotationPresent(PlayerCache.class)) {
                    continue;
                }
                String location = instance.getClass().getName() + "#" + field.getName();
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    diagnostics.add(
                            ErrorCode.CONTAINER_INVALID_PLAYER_CACHE,
                            location,
                            "a player cache field must not be static");
                    continue;
                }
                if (field.isAnnotationPresent(Autowired.class)) {
                    diagnostics.add(
                            ErrorCode.CONTAINER_INVALID_PLAYER_CACHE,
                            location,
                            "a field cannot be both @Autowired and @PlayerCache");
                    continue;
                }
                Shape shape = shapeOf(field);
                if (shape == null) {
                    diagnostics.add(
                            ErrorCode.CONTAINER_INVALID_PLAYER_CACHE,
                            location,
                            "a player cache field must be Map<UUID, ?>, Set<UUID> or Map<?, UUID>");
                    continue;
                }
                Object value;
                try {
                    Reflection.makeAccessible(field);
                    value = field.get(instance);
                } catch (ReflectiveOperationException failure) {
                    diagnostics.add(
                            ErrorCode.CONTAINER_INVALID_PLAYER_CACHE,
                            location,
                            "cannot read the player cache field: " + failure.getMessage());
                    continue;
                }
                if (value == null) {
                    diagnostics.add(
                            ErrorCode.CONTAINER_INVALID_PLAYER_CACHE,
                            location,
                            "a player cache field must be initialized before activation");
                    continue;
                }
                bindings.add(new Binding(location, shape, value));
            }
        }
    }

    private static Shape shapeOf(Field field) {
        if (!(field.getGenericType() instanceof ParameterizedType parameterized)) {
            return null;
        }
        Type raw = parameterized.getRawType();
        if (!(raw instanceof Class<?> rawClass)) {
            return null;
        }
        Type[] arguments = parameterized.getActualTypeArguments();
        if (Set.class.isAssignableFrom(rawClass) && arguments.length == 1) {
            return isUuid(arguments[0]) ? Shape.SET : null;
        }
        if (Map.class.isAssignableFrom(rawClass) && arguments.length == 2) {
            if (isUuid(arguments[0])) {
                return Shape.MAP_KEY;
            }
            if (isUuid(arguments[1])) {
                return Shape.MAP_VALUE;
            }
        }
        return null;
    }

    private static boolean isUuid(Type type) {
        return type instanceof Class<?> clazz && clazz == UUID.class;
    }

    /**
     * Removes every entry belonging to the player. A failing collection is logged and does not stop
     * the remaining bindings.
     */
    public void purge(UUID playerId, Logger logger) {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(logger, "logger");
        for (Binding binding : bindings) {
            try {
                binding.remove(playerId, logger);
            } catch (RuntimeException failure) {
                logger.log(
                        Level.WARNING,
                        PREFIX
                                + ErrorCode.CONTAINER_INVALID_PLAYER_CACHE
                                + " cannot purge "
                                + binding.location()
                                + ": "
                                + failure.getMessage(),
                        failure);
            }
        }
    }

    /** The number of tracked fields, for diagnostics and tests. */
    public int size() {
        return bindings.size();
    }

    private enum Shape {
        SET,
        MAP_KEY,
        MAP_VALUE
    }

    private record Binding(String location, Shape shape, Object collection) {

        @SuppressWarnings("unchecked")
        private void remove(UUID playerId, Logger logger) {
            Object target = collection;
            List<AutoCloseable> resources = new ArrayList<>();
            synchronized (target) {
                switch (shape) {
                    case SET -> ((Set<UUID>) target).remove(playerId);
                    case MAP_KEY -> {
                        var entries = ((Map<UUID, ?>) target).entrySet().iterator();
                        while (entries.hasNext()) {
                            var entry = entries.next();
                            if (playerId.equals(entry.getKey())) {
                                entries.remove();
                                closeable(entry.getValue()).ifPresent(resources::add);
                            }
                        }
                    }
                    case MAP_VALUE -> {
                        var entries = ((Map<?, UUID>) target).entrySet().iterator();
                        while (entries.hasNext()) {
                            var entry = entries.next();
                            if (playerId.equals(entry.getValue())) {
                                entries.remove();
                                closeable(entry.getKey()).ifPresent(resources::add);
                            }
                        }
                    }
                }
            }
            for (AutoCloseable resource : resources) {
                try {
                    resource.close();
                } catch (Exception failure) {
                    logger.log(
                            Level.WARNING,
                            PREFIX
                                    + ErrorCode.CONTAINER_PLAYER_CACHE_CLEANUP_FAILED
                                    + " cannot close "
                                    + resource.getClass().getName()
                                    + ": "
                                    + failure.getMessage(),
                            failure);
                }
            }
        }

        private static Optional<AutoCloseable> closeable(Object value) {
            return value instanceof AutoCloseable resource
                    ? Optional.of(resource)
                    : Optional.empty();
        }
    }
}
