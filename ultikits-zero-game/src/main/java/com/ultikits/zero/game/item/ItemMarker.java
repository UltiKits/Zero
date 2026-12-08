package com.ultikits.zero.game.item;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Reads and writes the stable marker stored in an item's persistent data container. Markers survive
 * serialisation and are the identity the item slice uses to rebuild rich items; they are never
 * derived from display names.
 *
 * <p>Use {@link #forPlugin(Plugin)} for plugin-scoped keys. The static methods remain for simple
 * items and use the shared {@code zero:item_marker} keys.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.2.0
 */
public final class ItemMarker {

    private static final Pattern PATTERN = Pattern.compile("[A-Za-z0-9_.:-]{1,64}");
    private static final ItemMarker DEFAULT =
            new ItemMarker(
                    Objects.requireNonNull(NamespacedKey.fromString("zero:item_marker")),
                    Objects.requireNonNull(NamespacedKey.fromString("zero:item_spec")));

    private final NamespacedKey markerKey;
    private final NamespacedKey specKey;

    /** Creates a marker bound to two explicit keys, normally from {@link #forPlugin(Plugin)}. */
    public ItemMarker(NamespacedKey markerKey, NamespacedKey specKey) {
        this.markerKey = Objects.requireNonNull(markerKey, "markerKey");
        this.specKey = Objects.requireNonNull(specKey, "specKey");
    }

    /** Creates a marker whose keys live in the plugin's namespace. */
    public static ItemMarker forPlugin(Plugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        return new ItemMarker(
                new NamespacedKey(plugin, "item_marker"), new NamespacedKey(plugin, "item_spec"));
    }

    /** The shared default marker instance. */
    public static ItemMarker defaultMarker() {
        return DEFAULT;
    }

    /** Writes a marker, replacing an existing one. */
    public static void write(ItemStack stack, String marker) {
        DEFAULT.writeTo(stack, marker);
    }

    /** Reads the marker, or an empty optional for an unmarked stack. */
    public static Optional<String> read(ItemStack stack) {
        return DEFAULT.readFrom(stack);
    }

    /** Removes the marker; the spec snapshot is left untouched. */
    public static void clear(ItemStack stack) {
        DEFAULT.clearFrom(stack);
    }

    /** Writes a marker with this instance's key. */
    public void writeTo(ItemStack stack, String marker) {
        Objects.requireNonNull(stack, "stack");
        validate(marker);
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(markerKey, PersistentDataType.STRING, marker);
        stack.setItemMeta(meta);
    }

    /** Reads a marker with this instance's key. */
    public Optional<String> readFrom(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        ItemMeta meta = stack.getItemMeta();
        return Optional.ofNullable(
                meta.getPersistentDataContainer().get(markerKey, PersistentDataType.STRING));
    }

    /** Removes this instance's marker. */
    public void clearFrom(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().remove(markerKey);
        stack.setItemMeta(meta);
    }

    NamespacedKey markerKey() {
        return markerKey;
    }

    NamespacedKey specKey() {
        return specKey;
    }

    static void validate(String marker) {
        Objects.requireNonNull(marker, "marker");
        if (!PATTERN.matcher(marker).matches()) {
            throw new IllegalArgumentException("invalid item marker: " + marker);
        }
    }
}
