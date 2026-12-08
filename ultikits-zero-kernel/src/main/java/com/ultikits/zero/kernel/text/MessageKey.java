package com.ultikits.zero.kernel.text;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A namespaced catalog key in {@code namespace:path} form. The namespace is bound to the plugin by
 * {@code Messages}; the path is the dotted YAML key in a catalog file.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public record MessageKey(String namespace, String path) {

    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_-]+");
    private static final Pattern PATH = Pattern.compile("[a-zA-Z0-9_.-]+");

    public MessageKey {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        if (!NAMESPACE.matcher(namespace).matches()) {
            throw new IllegalArgumentException("Invalid message namespace: " + namespace);
        }
        if (!PATH.matcher(path).matches()) {
            throw new IllegalArgumentException("Invalid message path: " + path);
        }
    }

    /** Parses a {@code namespace:path} key. */
    public static MessageKey of(String namespaced) {
        Objects.requireNonNull(namespaced, "namespaced");
        int separator = namespaced.indexOf(':');
        if (separator <= 0 || separator == namespaced.length() - 1) {
            throw new IllegalArgumentException(
                    "Message key must be namespace:path, got: " + namespaced);
        }
        return new MessageKey(
                namespaced.substring(0, separator).toLowerCase(java.util.Locale.ROOT),
                namespaced.substring(separator + 1));
    }

    @Override
    public String toString() {
        return namespace + ":" + path;
    }
}
