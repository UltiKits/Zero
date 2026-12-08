package com.ultikits.zero.game.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.text.Text;
import java.util.Optional;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class ItemsTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void rendersAndRebuildsASpec() {
        ItemSpec spec =
                Items.builder(Material.DIAMOND_SWORD)
                        .name(Text.parsed("<red>Blade"))
                        .lore(Text.plain("A fine blade"))
                        .amount(1)
                        .glow()
                        .customModelData(7)
                        .marker("demo:blade")
                        .build();

        ItemStack stack = Items.render(spec);

        assertThat(stack.getType()).isEqualTo(Material.DIAMOND_SWORD);
        assertThat(
                        PlainTextComponentSerializer.plainText()
                                .serialize(stack.getItemMeta().displayName()))
                .isEqualTo("Blade");
        assertThat(stack.getItemMeta().lore()).hasSize(1);
        assertThat(ItemMarker.read(stack)).contains("demo:blade");
        assertThat(stack.getItemMeta().hasCustomModelData()).isTrue();
        assertThat(stack.getItemMeta().getCustomModelData()).isEqualTo(7);

        ItemSpec rebuilt = Items.read(stack).orElseThrow();
        assertThat(rebuilt.material()).isEqualTo(Material.DIAMOND_SWORD);
        assertThat(rebuilt.amount()).isEqualTo(1);
        assertThat(rebuilt.name().orElseThrow().value()).isEqualTo("<red>Blade");
        assertThat(rebuilt.name().orElseThrow().isParsed()).isTrue();
        assertThat(rebuilt.lore()).hasSize(1);
        assertThat(rebuilt.lore().get(0).value()).isEqualTo("A fine blade");
        assertThat(rebuilt.glow()).isTrue();
        assertThat(rebuilt.customModelData()).hasValue(7);
        assertThat(rebuilt.marker()).contains("demo:blade");
    }

    @Test
    void plainStacksHaveNoSnapshot() {
        ItemStack stack = new ItemStack(Material.STONE);
        assertThat(Items.read(stack)).isEmpty();
        assertThat(ItemMarker.read(stack)).isEmpty();
    }

    @Test
    void markerCanBeWrittenAndCleared() {
        ItemStack stack = new ItemStack(Material.STONE);
        ItemMarker.write(stack, "shop:entry");
        assertThat(ItemMarker.read(stack)).contains("shop:entry");
        ItemMarker.clear(stack);
        assertThat(ItemMarker.read(stack)).isEmpty();
    }

    @Test
    void invalidMarkerIsRejected() {
        assertThatThrownBy(() -> ItemMarker.write(new ItemStack(Material.STONE), "bad marker"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Items.builder(Material.STONE).marker("bad marker"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void specDefaultsAreStable() {
        ItemSpec spec = Items.builder(Material.STONE).build();
        assertThat(spec.amount()).isEqualTo(1);
        assertThat(spec.name()).isEqualTo(Optional.empty());
        assertThat(spec.lore()).isEmpty();
        assertThat(spec.glow()).isFalse();
        assertThat(spec.customModelData()).isEmpty();
        assertThat(spec.marker()).isEmpty();
    }
}
