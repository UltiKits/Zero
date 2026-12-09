package com.ultikits.zero.kernel.data;

import java.util.List;

/**
 * One page of query results. The index is zero-based; {@code total} is the count before paging.
 *
 * @param content the entities on this page
 * @param index the zero-based page index
 * @param size the requested page size
 * @param total the total number of matching entities
 * @param <T> the entity type
 * @since 0.1.0
 */
public record Page<T>(List<T> content, int index, int size, long total) {

    public Page {
        content = List.copyOf(content);
        if (index < 0) {
            throw new IllegalArgumentException("page index must not be negative");
        }
        if (size < 1) {
            throw new IllegalArgumentException("page size must be positive");
        }
        if (total < 0) {
            throw new IllegalArgumentException("total must not be negative");
        }
    }

    /** The number of pages, at least one even when the result is empty. */
    public int totalPages() {
        return (int) Math.max(1, (total + size - 1) / size);
    }

    public boolean hasNext() {
        return index + 1 < totalPages();
    }

    public boolean hasPrevious() {
        return index > 0;
    }
}
