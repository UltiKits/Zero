package com.ultikits.zero.platform.data.json.internal;

import com.ultikits.zero.kernel.data.Query;
import java.util.Collection;
import java.util.Objects;

/**
 * Evaluates {@link Query} conditions against an entity. Equality keeps the index-friendly shape;
 * the ordering operators compare the stored value and the converted query value with the same
 * helper the sort uses, and a stored {@code null} never satisfies an ordering operator.
 */
final class QueryMatcher {

    private QueryMatcher() {}

    static boolean matches(EntityMetadata<?, ?> metadata, Object entity, Query query) {
        for (Query.Condition condition : query.conditions()) {
            if (!matchesCondition(metadata, entity, condition)) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesCondition(
            EntityMetadata<?, ?> metadata, Object entity, Query.Condition condition) {
        String column = condition.column();
        Class<?> type = metadata.typeOf(column);
        Object actual = metadata.readValue(entity, column);
        Object expected = condition.value();
        if (condition.op() == Query.Op.IN) {
            return in(metadata, type, actual, expected);
        }
        if (condition.op() == Query.Op.EQUAL) {
            return equal(metadata, type, actual, expected);
        }
        if (condition.op() == Query.Op.NOT_EQUAL) {
            return !equal(metadata, type, actual, expected);
        }
        if (condition.op() == Query.Op.LIKE) {
            return like(actual, expected);
        }
        Integer comparison = compare(metadata, type, actual, expected);
        if (comparison == null) {
            return false;
        }
        return switch (condition.op()) {
            case GREATER -> comparison > 0;
            case GREATER_OR_EQUAL -> comparison >= 0;
            case LESS -> comparison < 0;
            case LESS_OR_EQUAL -> comparison <= 0;
            default -> false;
        };
    }

    private static boolean equal(
            EntityMetadata<?, ?> metadata, Class<?> type, Object actual, Object expected) {
        try {
            Object converted = metadata.convertValue(expected, type);
            return Objects.equals(
                    metadata.normalizeValue(actual), metadata.normalizeValue(converted));
        } catch (IllegalArgumentException failure) {
            return false;
        }
    }

    private static boolean in(
            EntityMetadata<?, ?> metadata, Class<?> type, Object actual, Object expected) {
        if (!(expected instanceof Collection<?> values)) {
            return false;
        }
        for (Object element : values) {
            if (equal(metadata, type, actual, element)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Case-insensitive wildcard match for string columns; {@code %} matches any sequence and {@code
     * _} one character. Non-string values never match.
     */
    private static boolean like(Object actual, Object expected) {
        if (!(actual instanceof String text) || !(expected instanceof String pattern)) {
            return false;
        }
        int textIndex = 0;
        int patternIndex = 0;
        int star = -1;
        int starText = 0;
        while (textIndex < text.length()) {
            if (patternIndex < pattern.length()
                    && (pattern.charAt(patternIndex) == '_'
                            || lower(pattern.charAt(patternIndex))
                                    == lower(text.charAt(textIndex)))) {
                textIndex++;
                patternIndex++;
            } else if (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '%') {
                star = patternIndex++;
                starText = textIndex;
            } else if (star >= 0) {
                patternIndex = star + 1;
                textIndex = ++starText;
            } else {
                return false;
            }
        }
        while (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '%') {
            patternIndex++;
        }
        return patternIndex == pattern.length();
    }

    private static char lower(char value) {
        return Character.toLowerCase(value);
    }

    private static Integer compare(
            EntityMetadata<?, ?> metadata, Class<?> type, Object actual, Object expected) {
        if (actual == null || expected == null) {
            return null;
        }
        Object converted;
        try {
            converted = metadata.convertValue(expected, type);
        } catch (IllegalArgumentException failure) {
            return null;
        }
        if (converted == null) {
            return null;
        }
        return EntityMetadata.compareValues(actual, converted);
    }
}
