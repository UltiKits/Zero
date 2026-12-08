package com.ultikits.zero.game.item;

import com.ultikits.zero.kernel.text.Text;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Pattern;
import org.bukkit.Material;

/**
 * An immutable description of a rich item. Render it with {@link Items#render(ItemSpec)}; the
 * resulting stack carries a marker and a JSON snapshot so it can be rebuilt after a restart.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#CALLER}.
 *
 * @since 0.1.0
 */
public final class ItemSpec {

    private static final Pattern MARKER = Pattern.compile("[A-Za-z0-9_.:-]{1,64}");

    private final Material material;
    private final int amount;
    private final Text name;
    private final List<Text> lore;
    private final boolean glow;
    private final Integer customModelData;
    private final String marker;

    private ItemSpec(Builder builder) {
        this.material = builder.material;
        this.amount = builder.amount;
        this.name = builder.name;
        this.lore = List.copyOf(builder.lore);
        this.glow = builder.glow;
        this.customModelData = builder.customModelData;
        this.marker = builder.marker;
    }

    public static Builder builder(Material material) {
        return new Builder(material);
    }

    public Material material() {
        return material;
    }

    public int amount() {
        return amount;
    }

    public Optional<Text> name() {
        return Optional.ofNullable(name);
    }

    public List<Text> lore() {
        return lore;
    }

    public boolean glow() {
        return glow;
    }

    public OptionalInt customModelData() {
        return customModelData == null ? OptionalInt.empty() : OptionalInt.of(customModelData);
    }

    public Optional<String> marker() {
        return Optional.ofNullable(marker);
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

        private Builder(Material material) {
            this.material = Objects.requireNonNull(material, "material");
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

        public ItemSpec build() {
            return new ItemSpec(this);
        }
    }
}
