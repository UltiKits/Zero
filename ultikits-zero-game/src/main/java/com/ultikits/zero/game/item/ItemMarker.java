package com.ultikits.zero.game.item;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Reads and writes the stable marker stored in an item's persistent data container. Markers survive
 * serialisation and are the identity the item slice uses to rebuild rich items; they are never
 * derived from display names.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public final class ItemMarker {

    private static final Pattern PATTERN = Pattern.compile("[A-Za-z0-9_.:-]{1,64}");

    static final NamespacedKey MARKER_KEY =
            Objects.requireNonNull(NamespacedKey.fromString("zero:item_marker"));
    static final NamespacedKey SPEC_KEY =
            Objects.requireNonNull(NamespacedKey.fromString("zero:item_spec"));

    private ItemMarker() {}

    /** Writes a marker, replacing an existing one. */
    public static void write(ItemStack stack, String marker) {
        Objects.requireNonNull(stack, "stack");
        validate(marker);
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(MARKER_KEY, PersistentDataType.STRING, marker);
        stack.setItemMeta(meta);
    }

    /** Reads the marker, or an empty optional for an unmarked stack. */
    public static Optional<String> read(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        ItemMeta meta = stack.getItemMeta();
        return Optional.ofNullable(
                meta.getPersistentDataContainer().get(MARKER_KEY, PersistentDataType.STRING));
    }

    /** Removes the marker; the spec snapshot is left untouched. */
    public static void clear(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().remove(MARKER_KEY);
        stack.setItemMeta(meta);
    }

    static void validate(String marker) {
        Objects.requireNonNull(marker, "marker");
        if (!PATTERN.matcher(marker).matches()) {
            throw new IllegalArgumentException("invalid item marker: " + marker);
        }
    }
}
