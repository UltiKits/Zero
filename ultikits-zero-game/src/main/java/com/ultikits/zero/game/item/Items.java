package com.ultikits.zero.game.item;

import com.ultikits.zero.game.item.spi.ItemRenderer;
import com.ultikits.zero.kernel.text.Text;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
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

    private Items() {}

    public static ItemSpec.Builder builder(Material material) {
        return ItemSpec.builder(material);
    }

    /** Renders a stack; this is the default {@link ItemRenderer}. */
    public static ItemStack render(ItemSpec spec) {
        Objects.requireNonNull(spec, "spec");
        ItemStack stack = new ItemStack(spec.material(), spec.amount());
        ItemMeta meta = stack.getItemMeta();
        spec.name().ifPresent(name -> meta.displayName(component(name)));
        if (!spec.lore().isEmpty()) {
            List<Component> lore = spec.lore().stream().map(Items::component).toList();
            meta.lore(lore);
        }
        if (spec.glow()) {
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        spec.customModelData().ifPresent(data -> meta.setCustomModelData(data));
        spec.marker()
                .ifPresent(
                        marker ->
                                meta.getPersistentDataContainer()
                                        .set(
                                                ItemMarker.MARKER_KEY,
                                                PersistentDataType.STRING,
                                                marker));
        meta.getPersistentDataContainer()
                .set(ItemMarker.SPEC_KEY, PersistentDataType.STRING, ItemJson.write(spec));
        stack.setItemMeta(meta);
        return stack;
    }

    /** Reads a rendered stack, or an empty optional for a stack without a valid snapshot. */
    public static Optional<ItemSpec> read(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        String json =
                stack.getItemMeta()
                        .getPersistentDataContainer()
                        .get(ItemMarker.SPEC_KEY, PersistentDataType.STRING);
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(ItemJson.read(json));
        } catch (IllegalArgumentException failure) {
            return Optional.empty();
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
        return text.isParsed()
                ? MINI_MESSAGE.deserialize(text.value())
                : Component.text(text.value());
    }
}
