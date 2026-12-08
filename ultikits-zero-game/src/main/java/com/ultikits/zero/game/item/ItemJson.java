package com.ultikits.zero.game.item;

import com.ultikits.zero.kernel.text.MessageKey;
import com.ultikits.zero.kernel.text.Text;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;

/** Encodes an item spec as JSON and rebuilds it; the format is deliberately additive. */
final class ItemJson {

    private ItemJson() {}

    static String write(ItemSpec spec) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("material", spec.material().name());
        root.put("amount", spec.amount());
        spec.name().ifPresent(name -> root.put("name", text(name)));
        if (!spec.lore().isEmpty()) {
            List<Object> lore = new ArrayList<>(spec.lore().size());
            for (Text line : spec.lore()) {
                lore.add(text(line));
            }
            root.put("lore", lore);
        }
        if (spec.glow()) {
            root.put("glow", true);
        }
        spec.customModelData().ifPresent(data -> root.put("customModelData", data));
        spec.marker().ifPresent(marker -> root.put("marker", marker));
        return Json.write(root);
    }

    static ItemSpec read(String json) {
        Object parsed = Json.parse(json);
        if (!(parsed instanceof Map<?, ?> raw)) {
            throw new IllegalArgumentException("item snapshot must be an object");
        }
        String materialName = requiredString(raw, "material");
        Material material = Material.matchMaterial(materialName);
        if (material == null) {
            throw new IllegalArgumentException("unknown material: " + materialName);
        }
        ItemSpec.Builder builder = ItemSpec.builder(material);
        if (raw.get("amount") instanceof Number amount) {
            builder.amount(amount.intValue());
        }
        if (raw.get("name") instanceof Map<?, ?> name) {
            builder.name(readText(name));
        }
        if (raw.get("lore") instanceof List<?> lore) {
            List<Text> lines = new ArrayList<>(lore.size());
            for (Object line : lore) {
                if (!(line instanceof Map<?, ?> text)) {
                    throw new IllegalArgumentException("lore entries must be text objects");
                }
                lines.add(readText(text));
            }
            builder.lore(lines);
        }
        if (Boolean.TRUE.equals(raw.get("glow"))) {
            builder.glow();
        }
        if (raw.get("customModelData") instanceof Number data) {
            builder.customModelData(data.intValue());
        }
        if (raw.get("marker") instanceof String marker) {
            builder.marker(marker);
        }
        return builder.build();
    }

    private static Map<String, Object> text(Text text) {
        Map<String, Object> value = new LinkedHashMap<>();
        if (text.isKey()) {
            value.put("key", text.key().orElseThrow().toString());
        } else {
            value.put("value", text.value());
            if (text.isParsed()) {
                value.put("parsed", true);
            }
        }
        return value;
    }

    private static Text readText(Map<?, ?> value) {
        if (value.get("key") instanceof String key) {
            return Text.key(MessageKey.of(key));
        }
        Object raw = value.get("value");
        if (!(raw instanceof String text)) {
            throw new IllegalArgumentException("text value must be a string");
        }
        return Boolean.TRUE.equals(value.get("parsed")) ? Text.parsed(text) : Text.plain(text);
    }

    private static String requiredString(Map<?, ?> value, String key) {
        if (!(value.get(key) instanceof String text)) {
            throw new IllegalArgumentException("missing string field: " + key);
        }
        return text;
    }
}
