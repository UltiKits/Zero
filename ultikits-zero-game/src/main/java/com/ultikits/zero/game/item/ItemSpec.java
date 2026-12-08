package com.ultikits.zero.game.item;

import com.ultikits.zero.kernel.text.Text;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;
import org.bukkit.Material;

/**
 * An immutable description of a rich item. Render it with {@link Items#render(ItemSpec)}; the
 * resulting stack carries a marker and a JSON snapshot so it can be rebuilt after a restart. Use
 * {@link #toBuilder()} to derive a modified spec without rebuilding every field.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public final class ItemSpec {

    private static final Pattern MARKER = Pattern.compile("[A-Za-z0-9_.:-]{1,64}");
    private static final Set<String> VALUED_COMPONENTS =
            Set.of(
                    DataComponentTypes.MAX_STACK_SIZE.key().asString(),
                    DataComponentTypes.MAX_DAMAGE.key().asString(),
                    DataComponentTypes.DAMAGE.key().asString(),
                    DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE.key().asString(),
                    DataComponentTypes.ITEM_MODEL.key().asString(),
                    DataComponentTypes.TOOLTIP_STYLE.key().asString());
    private static final Set<String> FLAG_COMPONENTS =
            Set.of(DataComponentTypes.UNBREAKABLE.key().asString());

    private final Material material;
    private final int amount;
    private final Text name;
    private final List<Text> lore;
    private final boolean glow;
    private final Integer customModelData;
    private final String marker;
    private final Map<DataComponentType, Object> components;
    private final Set<DataComponentType> flags;
    private final Map<DataComponentType, Object> rawComponents;
    private final Set<DataComponentType> rawFlags;

    private ItemSpec(Builder builder) {
        this.material = builder.material;
        this.amount = builder.amount;
        this.name = builder.name;
        this.lore = List.copyOf(builder.lore);
        this.glow = builder.glow;
        this.customModelData = builder.customModelData;
        this.marker = builder.marker;
        this.components = Map.copyOf(builder.components);
        this.flags = Set.copyOf(builder.flags);
        this.rawComponents = Map.copyOf(builder.rawComponents);
        this.rawFlags = Set.copyOf(builder.rawFlags);
    }

    public static Builder builder(Material material) {
        return new Builder(material);
    }

    /**
     * Copies this specification into a new builder. The returned builder is independent; changing
     * it never mutates this value.
     *
     * @return a builder initialized with every field of this spec
     * @since 0.3.0
     */
    public Builder toBuilder() {
        return new Builder(this);
    }

    /** The base material. */
    public Material material() {
        return material;
    }

    /** The stack amount, from 1 to 64. */
    public int amount() {
        return amount;
    }

    /** The display name template, or an empty optional when the material name is kept. */
    public Optional<Text> name() {
        return Optional.ofNullable(name);
    }

    /** The lore lines in display order. */
    public List<Text> lore() {
        return lore;
    }

    /** Whether the rendered stack glints. */
    public boolean glow() {
        return glow;
    }

    /** The custom model data value, or an empty optional when none is set. */
    public OptionalInt customModelData() {
        return customModelData == null ? OptionalInt.empty() : OptionalInt.of(customModelData);
    }

    /** The marker value written to the persistent data container, when set. */
    public Optional<String> marker() {
        return Optional.ofNullable(marker);
    }

    /** The controlled data components applied when the stack is rendered. */
    public Map<DataComponentType, Object> components() {
        return components;
    }

    /** The controlled non-valued data components (flags) applied when the stack is rendered. */
    public Set<DataComponentType> flags() {
        return flags;
    }

    /**
     * The valued data components added through {@link Builder#data(DataComponentType.Valued,
     * Object)}. They are applied to the rendered stack but are deliberately absent from the JSON
     * snapshot, so {@link Items#read(ItemStack)} cannot recover them.
     *
     * @return the raw valued components, keyed by component type
     * @since 0.4.0
     */
    public Map<DataComponentType, Object> rawComponents() {
        return rawComponents;
    }

    /**
     * The non-valued data components added through {@link
     * Builder#data(DataComponentType.NonValued)}. Like {@link #rawComponents()} they are applied
     * but not snapshotted.
     *
     * @return the raw non-valued components
     * @since 0.4.0
     */
    public Set<DataComponentType> rawFlags() {
        return rawFlags;
    }

    /** Resolves one of the controlled component keys, or returns {@code null}. */
    public static DataComponentType allowedComponent(String key) {
        return switch (key) {
            case "minecraft:max_stack_size" -> DataComponentTypes.MAX_STACK_SIZE;
            case "minecraft:max_damage" -> DataComponentTypes.MAX_DAMAGE;
            case "minecraft:damage" -> DataComponentTypes.DAMAGE;
            case "minecraft:enchantment_glint_override" ->
                    DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE;
            case "minecraft:item_model" -> DataComponentTypes.ITEM_MODEL;
            case "minecraft:tooltip_style" -> DataComponentTypes.TOOLTIP_STYLE;
            case "minecraft:unbreakable" -> DataComponentTypes.UNBREAKABLE;
            default -> null;
        };
    }

    /** Builds a validated spec; all text values are rendered when the stack is created. */
    public static final class Builder {

        private final Material material;
        private int amount = 1;
        private Text name;
        private List<Text> lore = new ArrayList<>();
        private boolean glow;
        private Integer customModelData;
        private String marker;
        private final Map<DataComponentType, Object> components = new LinkedHashMap<>();
        private final Set<DataComponentType> flags = new LinkedHashSet<>();
        private final Map<DataComponentType, Object> rawComponents = new LinkedHashMap<>();
        private final Set<DataComponentType> rawFlags = new LinkedHashSet<>();

        private Builder(Material material) {
            this.material = Objects.requireNonNull(material, "material");
        }

        private Builder(ItemSpec spec) {
            this.material = spec.material;
            this.amount = spec.amount;
            this.name = spec.name;
            this.lore = new ArrayList<>(spec.lore);
            this.glow = spec.glow;
            this.customModelData = spec.customModelData;
            this.marker = spec.marker;
            this.components.putAll(spec.components);
            this.flags.addAll(spec.flags);
            this.rawComponents.putAll(spec.rawComponents);
            this.rawFlags.addAll(spec.rawFlags);
        }

        public Builder amount(int amount) {
            if (amount < 1 || amount > 64) {
                throw new IllegalArgumentException("amount must be between 1 and 64");
            }
            this.amount = amount;
            return this;
        }

        public Builder name(Text name) {
            this.name = Objects.requireNonNull(name, "name");
            return this;
        }

        public Builder lore(Collection<Text> lore) {
            this.lore = new ArrayList<>(Objects.requireNonNull(lore, "lore"));
            return this;
        }

        public Builder lore(Text... lore) {
            return lore(List.of(lore));
        }

        /**
         * Appends lore lines to the existing list instead of replacing it.
         *
         * @param lines the lines to append
         * @return this builder
         * @since 0.4.0
         */
        public Builder addLore(Text... lines) {
            Objects.requireNonNull(lines, "lines");
            for (Text line : lines) {
                lore.add(Objects.requireNonNull(line, "line"));
            }
            return this;
        }

        public Builder glow() {
            this.glow = true;
            return this;
        }

        public Builder customModelData(Integer customModelData) {
            if (customModelData != null && customModelData < 0) {
                throw new IllegalArgumentException("custom model data must not be negative");
            }
            this.customModelData = customModelData;
            return this;
        }

        public Builder marker(String marker) {
            Objects.requireNonNull(marker, "marker");
            if (!MARKER.matcher(marker).matches()) {
                throw new IllegalArgumentException("invalid item marker: " + marker);
            }
            this.marker = marker;
            return this;
        }

        /** Applies a controlled valued data component. */
        public <T> Builder component(DataComponentType.Valued<T> type, T value) {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(value, "value");
            if (!VALUED_COMPONENTS.contains(type.key().asString())) {
                throw new IllegalArgumentException("unsupported item component: " + type.key());
            }
            if (type == DataComponentTypes.MAX_STACK_SIZE && value instanceof Integer amount) {
                if (amount < 1 || amount > 99) {
                    throw new IllegalArgumentException("max stack size must be between 1 and 99");
                }
            }
            components.put(type, value);
            return this;
        }

        /** Applies a controlled non-valued data component. */
        public Builder flag(DataComponentType.NonValued type) {
            Objects.requireNonNull(type, "type");
            if (!FLAG_COMPONENTS.contains(type.key().asString())) {
                throw new IllegalArgumentException("unsupported item flag: " + type.key());
            }
            flags.add(type);
            return this;
        }

        /**
         * Applies any valued data component, including one outside the controlled allowlist. Use it
         * for enchantments, attributes or other components that the controlled table does not
         * expose. The component is applied to the rendered stack after the controlled components,
         * so it wins on a conflict, and it is <strong>not</strong> written to the JSON snapshot:
         * {@link Items#read(ItemStack)} returns a spec without it, and a renderer has to re-apply
         * it on every render.
         *
         * @param type the component type
         * @param value the component value, of the type the component expects
         * @param <T> the component value type
         * @return this builder
         * @since 0.4.0
         */
        public <T> Builder data(DataComponentType.Valued<T> type, T value) {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(value, "value");
            rawComponents.put(type, value);
            return this;
        }

        /**
         * Applies any non-valued data component outside the controlled allowlist. It is applied but
         * not snapshotted, like {@link #data(DataComponentType.Valued, Object)}.
         *
         * @param type the component type
         * @return this builder
         * @since 0.4.0
         */
        public Builder data(DataComponentType.NonValued type) {
            Objects.requireNonNull(type, "type");
            rawFlags.add(type);
            return this;
        }

        public ItemSpec build() {
            return new ItemSpec(this);
        }
    }
}
