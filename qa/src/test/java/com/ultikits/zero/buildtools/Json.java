package com.ultikits.zero.buildtools;

import java.util.List;
import java.util.Map;

/** Tiny JSON writer for structure reports; avoids adding a serialization dependency. */
public final class Json {

    private Json() {}

    public static String write(Object value) {
        StringBuilder builder = new StringBuilder();
        write(builder, value, 0);
        return builder.append('\n').toString();
    }

    private static void write(StringBuilder builder, Object value, int depth) {
        if (value == null) {
            builder.append("null");
        } else if (value instanceof String string) {
            builder.append(quote(string));
        } else if (value instanceof Number || value instanceof Boolean) {
            builder.append(value);
        } else if (value instanceof Map<?, ?> map) {
            writeObject(builder, map, depth);
        } else if (value instanceof List<?> list) {
            writeArray(builder, list, depth);
        } else {
            throw new IllegalArgumentException("Unsupported JSON value: " + value.getClass());
        }
    }

    private static void writeObject(StringBuilder builder, Map<?, ?> map, int depth) {
        if (map.isEmpty()) {
            builder.append("{}");
            return;
        }
        builder.append("{\n");
        int index = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            indent(builder, depth + 1);
            builder.append(quote(String.valueOf(entry.getKey()))).append(": ");
            write(builder, entry.getValue(), depth + 1);
            builder.append(++index < map.size() ? ",\n" : "\n");
        }
        indent(builder, depth);
        builder.append('}');
    }

    private static void writeArray(StringBuilder builder, List<?> list, int depth) {
        if (list.isEmpty()) {
            builder.append("[]");
            return;
        }
        builder.append("[\n");
        for (int index = 0; index < list.size(); index++) {
            indent(builder, depth + 1);
            write(builder, list.get(index), depth + 1);
            builder.append(index + 1 < list.size() ? ",\n" : "\n");
        }
        indent(builder, depth);
        builder.append(']');
    }

    private static void indent(StringBuilder builder, int depth) {
        builder.append("  ".repeat(depth));
    }

    public static String quote(String value) {
        StringBuilder builder = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> {
                    if (character < 0x20) {
                        builder.append(String.format("\\u%04x", (int) character));
                    } else {
                        builder.append(character);
                    }
                }
            }
        }
        return builder.append('"').toString();
    }
}
