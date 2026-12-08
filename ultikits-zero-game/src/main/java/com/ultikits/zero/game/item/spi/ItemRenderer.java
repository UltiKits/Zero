package com.ultikits.zero.game.item.spi;

import com.ultikits.zero.game.item.ItemSpec;
import net.kyori.adventure.audience.Audience;
import org.bukkit.inventory.ItemStack;

/**
 * Renders an {@link ItemSpec} into a stack. The default implementation is {@link
 * com.ultikits.zero.game.item.Items}; a custom renderer can add server-specific decorations while
 * still storing the same marker and JSON snapshot.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
@FunctionalInterface
public interface ItemRenderer {

    /** Renders the spec; the returned stack must be non-null. */
    ItemStack render(ItemSpec spec);

    /**
     * Renders the spec for a viewer. The default implementation ignores the viewer; localized
     * renderers override it to resolve catalog keys for the viewer's locale.
     */
    default ItemStack render(ItemSpec spec, Audience viewer) {
        return render(spec);
    }
}
