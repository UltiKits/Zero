package com.ultikits.zero.platform.paper.item.internal;

import com.ultikits.zero.game.item.ItemMarker;
import com.ultikits.zero.game.item.ItemSpec;
import com.ultikits.zero.game.item.Items;
import com.ultikits.zero.game.item.spi.ItemRenderer;
import com.ultikits.zero.game.text.Messages;
import java.util.Objects;
import net.kyori.adventure.audience.Audience;
import org.bukkit.inventory.ItemStack;

/**
 * The default platform renderer: literal and parsed text is rendered by {@link Items}, while
 * catalog keys are resolved through the plugin's {@link Messages} for the viewer's locale.
 */
public final class MessagesItemRenderer implements ItemRenderer {

    private final Messages messages;
    private final ItemMarker marker;

    public MessagesItemRenderer(Messages messages) {
        this(messages, ItemMarker.defaultMarker());
    }

    public MessagesItemRenderer(Messages messages, ItemMarker marker) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.marker = Objects.requireNonNull(marker, "marker");
    }

    @Override
    public ItemStack render(ItemSpec spec) {
        return Items.render(spec);
    }

    @Override
    public ItemStack render(ItemSpec spec, Audience viewer) {
        return Items.render(spec, messages, viewer, marker);
    }
}
