package com.ultikits.zero.game.item;

import com.ultikits.zero.game.item.spi.ItemRenderer;
import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.kernel.text.Text;
import io.papermc.paper.datacomponent.DataComponentType;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Renders rich items and reads them back. Every rendered stack carries the marker (when present)
 * and a JSON snapshot in its persistent data container, so it can be rebuilt without reading
 * display names.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
public final class Items {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final Base64.Encoder BASE64_ENCODER = Base64.getEncoder();
    private static final Base64.Decoder BASE64_DECODER = Base64.getDecoder();

    private Items() {}

    /** Starts an {@link ItemSpec} for a material. */
    public static ItemSpec.Builder builder(Material material) {
        return ItemSpec.builder(material);
    }

    /** Renders a stack; this is the default {@link ItemRenderer}. */
    public static ItemStack render(ItemSpec spec) {
        return render(spec, ItemMarker.defaultMarker(), Items::component);
    }

    /**
     * Renders a stack with catalog keys resolved through {@code messages} for the viewer's locale.
     * Plain and parsed text behave exactly like {@link #render(ItemSpec)}.
     */
    public static ItemStack render(ItemSpec spec, Messages messages, Audience viewer) {
        Objects.requireNonNull(messages, "messages");
        return render(spec, ItemMarker.defaultMarker(), text -> messages.render(viewer, text));
    }

    /** Renders a stack with a plugin-scoped marker and catalog-key resolution. */
    public static ItemStack render(
            ItemSpec spec, Messages messages, Audience viewer, ItemMarker marker) {
        Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(marker, "marker");
        return render(spec, marker, text -> messages.render(viewer, text));
    }

    /** Renders a stack with a plugin-scoped marker and the default text rendering. */
    public static ItemStack render(ItemSpec spec, ItemMarker marker) {
        return render(spec, marker, Items::component);
    }

    private static ItemStack render(
            ItemSpec spec, ItemMarker marker, Function<Text, Component> resolver) {
        Objects.requireNonNull(spec, "spec");
        ItemStack stack = new ItemStack(spec.material(), spec.amount());
        ItemMeta meta = stack.getItemMeta();
        spec.name().ifPresent(name -> meta.displayName(resolver.apply(name)));
        if (!spec.lore().isEmpty()) {
            List<Component> lore = spec.lore().stream().map(resolver).toList();
            meta.lore(lore);
        }
        if (spec.glow()) {
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        spec.customModelData().ifPresent(data -> meta.setCustomModelData(data));
        stack.setItemMeta(meta);
        ItemMeta enriched = stack.getItemMeta();
        spec.marker()
                .ifPresent(
                        value ->
                                enriched.getPersistentDataContainer()
                                        .set(marker.markerKey(), PersistentDataType.STRING, value));
        enriched.getPersistentDataContainer()
                .set(marker.specKey(), PersistentDataType.STRING, ItemJson.write(spec));
        stack.setItemMeta(enriched);
        for (DataComponentType flag : spec.flags()) {
            stack.setData((DataComponentType.NonValued) flag);
        }
        for (java.util.Map.Entry<DataComponentType, Object> entry : spec.components().entrySet()) {
            @SuppressWarnings("unchecked")
            DataComponentType.Valued<Object> type =
                    (DataComponentType.Valued<Object>) entry.getKey();
            stack.setData(type, entry.getValue());
        }
        // Raw components are applied last so they win over the controlled ones; they are not part
        // of the snapshot, so Items.read cannot reconstruct them.
        for (DataComponentType flag : spec.rawFlags()) {
            stack.setData((DataComponentType.NonValued) flag);
        }
        for (java.util.Map.Entry<DataComponentType, Object> entry :
                spec.rawComponents().entrySet()) {
            @SuppressWarnings("unchecked")
            DataComponentType.Valued<Object> type =
                    (DataComponentType.Valued<Object>) entry.getKey();
            stack.setData(type, entry.getValue());
        }
        return stack;
    }

    /** Reads a rendered stack, or an empty optional for a stack without a valid snapshot. */
    public static Optional<ItemSpec> read(ItemStack stack) {
        return read(stack, ItemMarker.defaultMarker());
    }

    /** Reads a rendered stack using a plugin-scoped marker. */
    public static Optional<ItemSpec> read(ItemStack stack, ItemMarker marker) {
        Objects.requireNonNull(stack, "stack");
        Objects.requireNonNull(marker, "marker");
        String json =
                stack.getItemMeta()
                        .getPersistentDataContainer()
                        .get(marker.specKey(), PersistentDataType.STRING);
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(ItemJson.read(json));
        } catch (IllegalArgumentException failure) {
            return Optional.empty();
        }
    }

    /**
     * Encodes one stack as Base64 text. The payload is Paper's NBT item bytes ({@link
     * ItemStack#serializeAsBytes()}), which the server migrates across Minecraft versions; it is
     * meant for persistence, not as a cross-server protocol. The text is about 4/3 of the binary
     * size and always contains only Base64 characters.
     *
     * @param stack the stack to encode
     * @return the Base64 representation
     * @since 0.2.0
     */
    public static String encode(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        return BASE64_ENCODER.encodeToString(stack.serializeAsBytes());
    }

    /**
     * Encodes an array of stacks as one Base64 payload, preserving order and empty slots.
     *
     * @param stacks the stacks to encode
     * @return the Base64 representation
     * @since 0.2.0
     */
    public static String encodeAll(ItemStack[] stacks) {
        Objects.requireNonNull(stacks, "stacks");
        return BASE64_ENCODER.encodeToString(ItemStack.serializeItemsAsBytes(stacks));
    }

    /**
     * Decodes one Base64 stack produced by {@link #encode(ItemStack)}.
     *
     * @param encoded the Base64 text
     * @return the decoded stack
     * @throws IllegalArgumentException when the text is not valid Base64 or not a valid item
     * @since 0.2.0
     */
    public static ItemStack decode(String encoded) {
        Objects.requireNonNull(encoded, "encoded");
        try {
            return ItemStack.deserializeBytes(BASE64_DECODER.decode(encoded));
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException("Invalid encoded item", failure);
        }
    }

    /**
     * Decodes one Base64 payload produced by {@link #encodeAll(ItemStack[])}.
     *
     * @param encoded the Base64 text
     * @return the decoded stacks, in the encoded order
     * @throws IllegalArgumentException when the text is not valid Base64 or not a valid item array
     * @since 0.2.0
     */
    public static ItemStack[] decodeAll(String encoded) {
        Objects.requireNonNull(encoded, "encoded");
        try {
            return ItemStack.deserializeItemsFromBytes(BASE64_DECODER.decode(encoded));
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException("Invalid encoded item array", failure);
        }
    }

    /**
     * Whether the text decodes as a single encoded stack.
     *
     * @param encoded the candidate Base64 text
     * @return {@code true} when {@link #decode(String)} would succeed
     * @since 0.2.0
     */
    public static boolean isEncoded(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return false;
        }
        try {
            decode(encoded);
            return true;
        } catch (IllegalArgumentException failure) {
            return false;
        }
    }

    /** The default renderer, suitable for configuration defaults. */
    public static ItemRenderer renderer() {
        return Items::render;
    }

    private static Component component(Text text) {
        if (text.isKey()) {
            return Component.text(text.key().orElseThrow().toString());
        }
        if (!text.isParsed()) {
            return Component.text(text.value());
        }
        TagResolver[] resolvers =
                text.arguments().stream()
                        .map(
                                argument ->
                                        argument.parsed()
                                                ? Placeholder.parsed(
                                                        argument.name(), argument.value())
                                                : Placeholder.unparsed(
                                                        argument.name(), argument.value()))
                        .toArray(TagResolver[]::new);
        return MINI_MESSAGE.deserialize(text.value(), resolvers);
    }
}
