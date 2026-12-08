package com.ultikits.zero.game.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.MessageKey;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.kernel.text.spi.TextBackend;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.kyori.adventure.text.Component;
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
    void controlledDataComponentsSurviveARoundTrip() {
        ItemSpec spec =
                Items.builder(Material.STONE)
                        .component(DataComponentTypes.MAX_STACK_SIZE, 16)
                        .component(
                                DataComponentTypes.ITEM_MODEL,
                                net.kyori.adventure.key.Key.key("demo:block"))
                        .component(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true)
                        .flag(DataComponentTypes.UNBREAKABLE)
                        .build();

        ItemStack stack = Items.render(spec);
        assertThat(stack.getData(DataComponentTypes.MAX_STACK_SIZE)).isEqualTo(16);
        assertThat(stack.getData(DataComponentTypes.ITEM_MODEL).asString()).isEqualTo("demo:block");
        assertThat(stack.getData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE)).isTrue();
        assertThat(stack.hasData(DataComponentTypes.UNBREAKABLE)).isTrue();

        ItemSpec rebuilt = Items.read(stack).orElseThrow();
        assertThat(rebuilt.components())
                .containsKeys(
                        DataComponentTypes.MAX_STACK_SIZE,
                        DataComponentTypes.ITEM_MODEL,
                        DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE);
        assertThat(rebuilt.flags()).contains(DataComponentTypes.UNBREAKABLE);
    }

    @Test
    void unsupportedComponentsAreRejected() {
        assertThatThrownBy(
                        () ->
                                Items.builder(Material.STONE)
                                        .component(
                                                DataComponentTypes.RARITY,
                                                org.bukkit.inventory.ItemRarity.EPIC))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void catalogKeysUseTheViewerLocale() {
        TextBackend backend =
                new TextBackend() {
                    @Override
                    public void load(Path catalogDirectory, Locale fallback) {}

                    @Override
                    public int messageCount() {
                        return 1;
                    }

                    @Override
                    public boolean hasMessage(String path) {
                        return path.equals("blade");
                    }

                    @Override
                    public Component render(Text text, List<Arg> args, Locale requested) {
                        return text.isKey()
                                ? Component.text("Blade")
                                : Component.text(text.value());
                    }
                };
        Messages messages = new Messages("test", backend, Locale.US, Path.of("."));
        ItemSpec spec =
                Items.builder(Material.DIAMOND_SWORD)
                        .name(Text.key(MessageKey.of("test:blade")))
                        .build();
        ItemStack stack = Items.render(spec, messages, null);
        assertThat(
                        PlainTextComponentSerializer.plainText()
                                .serialize(stack.getItemMeta().displayName()))
                .isEqualTo("Blade");
    }

    @Test
    void pluginScopedMarkersDoNotCollide() {
        org.bukkit.plugin.Plugin first =
                org.mockbukkit.mockbukkit.MockBukkit.createMockPlugin("First");
        org.bukkit.plugin.Plugin second =
                org.mockbukkit.mockbukkit.MockBukkit.createMockPlugin("Second");
        ItemMarker firstMarker = ItemMarker.forPlugin(first);
        ItemMarker secondMarker = ItemMarker.forPlugin(second);

        ItemStack stack =
                Items.render(
                        Items.builder(Material.STONE).marker("demo:shared").build(), firstMarker);

        assertThat(firstMarker.readFrom(stack)).contains("demo:shared");
        assertThat(secondMarker.readFrom(stack)).isEmpty();
        assertThat(Items.read(stack, firstMarker)).isPresent();
        assertThat(Items.read(stack, secondMarker)).isEmpty();
    }

    @Test
    void toBuilderCopiesWithoutMutatingTheOriginal() {
        ItemSpec original =
                Items.builder(Material.STONE).name(Text.plain("Original")).amount(1).glow().build();

        ItemSpec copy = original.toBuilder().name(Text.plain("Copy")).amount(3).build();

        assertThat(original.name().orElseThrow().value()).isEqualTo("Original");
        assertThat(original.amount()).isEqualTo(1);
        assertThat(copy.name().orElseThrow().value()).isEqualTo("Copy");
        assertThat(copy.amount()).isEqualTo(3);
        assertThat(copy.glow()).isTrue();
    }

    @Test
    void deferredArgumentsSurviveTheSnapshotAndRenderForTheViewer() {
        TextBackend backend =
                new TextBackend() {
                    @Override
                    public void load(Path catalogDirectory, Locale fallback) {}

                    @Override
                    public int messageCount() {
                        return 1;
                    }

                    @Override
                    public boolean hasMessage(String path) {
                        return path.equals("name");
                    }

                    @Override
                    public Component render(Text text, List<Arg> args, Locale requested) {
                        return Component.text(
                                text.isKey()
                                        ? args.stream()
                                                .filter(arg -> arg.name().equals("name"))
                                                .findFirst()
                                                .orElseThrow()
                                                .value()
                                        : text.value());
                    }
                };
        Messages messages = new Messages("test", backend, Locale.US, Path.of("."));
        ItemSpec spec =
                Items.builder(Material.DIAMOND_SWORD)
                        .name(Text.of(MessageKey.of("test:name"), Arg.string("name", "Ada")))
                        .build();

        ItemStack stack = Items.render(spec, messages, null);
        assertThat(
                        PlainTextComponentSerializer.plainText()
                                .serialize(stack.getItemMeta().displayName()))
                .isEqualTo("Ada");

        ItemSpec rebuilt = Items.read(stack).orElseThrow();
        assertThat(rebuilt.name().orElseThrow().arguments())
                .extracting(Arg::value)
                .containsExactly("Ada");
    }

    @Test
    void defaultRendererAppliesEmbeddedTemplateArguments() {
        ItemSpec spec =
                Items.builder(Material.DIAMOND_SWORD)
                        .name(Text.parsed("<green><name>", Arg.string("name", "<untrusted>")))
                        .build();

        ItemStack stack = Items.render(spec);

        assertThat(
                        PlainTextComponentSerializer.plainText()
                                .serialize(stack.getItemMeta().displayName()))
                .isEqualTo("<untrusted>");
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

    @Test
    void encodesAndDecodesSingleStacks() {
        ItemSpec spec =
                Items.builder(Material.DIAMOND_SWORD)
                        .name(Text.parsed("<red>Blade"))
                        .marker("demo:blade")
                        .build();
        ItemStack stack = Items.render(spec);

        String encoded = Items.encode(stack);

        assertThat(Items.isEncoded(encoded)).isTrue();
        ItemStack decoded = Items.decode(encoded);
        assertThat(decoded.getType()).isEqualTo(Material.DIAMOND_SWORD);
        assertThat(ItemMarker.read(decoded)).contains("demo:blade");
        assertThat(Items.read(decoded)).isPresent();
        assertThat(Items.read(decoded).orElseThrow().name().orElseThrow().value())
                .isEqualTo("<red>Blade");
    }

    @Test
    void encodesAndDecodesArrays() {
        ItemStack[] stacks = {new ItemStack(Material.STONE, 3), ItemStack.empty()};

        String encoded = Items.encodeAll(stacks);
        ItemStack[] decoded = Items.decodeAll(encoded);

        assertThat(decoded).hasSize(2);
        assertThat(decoded[0].getType()).isEqualTo(Material.STONE);
        assertThat(decoded[0].getAmount()).isEqualTo(3);
        assertThat(decoded[1].isEmpty()).isTrue();
    }

    @Test
    void rawComponentsAreAppliedButNotSnapshotted() {
        ItemSpec spec =
                Items.builder(Material.DIAMOND_SWORD)
                        .name(Text.plain("Blade"))
                        .data(DataComponentTypes.ITEM_NAME, Component.text("Raw name"))
                        .build();

        assertThat(spec.rawComponents()).containsKey(DataComponentTypes.ITEM_NAME);
        ItemStack stack = Items.render(spec);
        assertThat(stack.getData(DataComponentTypes.ITEM_NAME))
                .isEqualTo(Component.text("Raw name"));

        ItemSpec read = Items.read(stack).orElseThrow();
        assertThat(read.rawComponents()).isEmpty();
        assertThat(read.name().orElseThrow().value()).isEqualTo("Blade");
    }

    @Test
    void rawComponentsSurviveToBuilder() {
        ItemSpec spec =
                Items.builder(Material.STONE)
                        .data(DataComponentTypes.ITEM_NAME, Component.text("Raw"))
                        .build();

        ItemSpec derived = spec.toBuilder().amount(2).build();

        assertThat(derived.rawComponents()).containsKey(DataComponentTypes.ITEM_NAME);
        assertThat(derived.amount()).isEqualTo(2);
    }

    @Test
    void malformedEncodedItemsAreRejected() {
        assertThatThrownBy(() -> Items.decode("not-base64!!"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Items.isEncoded("not-base64!!")).isFalse();
        assertThat(Items.isEncoded("")).isFalse();
        assertThat(Items.isEncoded(null)).isFalse();
        assertThatThrownBy(() -> Items.decodeAll("AAAA"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
