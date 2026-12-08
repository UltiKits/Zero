package com.ultikits.zero.game.item;

import com.ultikits.zero.kernel.text.Arg;
import com.ultikits.zero.kernel.text.MessageKey;
import com.ultikits.zero.kernel.text.Text;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.key.Key;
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
        if (!spec.components().isEmpty()) {
            Map<String, Object> components = new LinkedHashMap<>();
            for (Map.Entry<io.papermc.paper.datacomponent.DataComponentType, Object> entry :
                    spec.components().entrySet()) {
                components.put(entry.getKey().key().asString(), encodeComponent(entry.getValue()));
            }
            root.put("components", components);
        }
        if (!spec.flags().isEmpty()) {
            List<String> flags = new ArrayList<>(spec.flags().size());
            for (io.papermc.paper.datacomponent.DataComponentType flag : spec.flags()) {
                flags.add(flag.key().asString());
            }
            root.put("flags", flags);
        }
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
        if (raw.get("components") instanceof Map<?, ?> components) {
            for (Map.Entry<?, ?> entry : components.entrySet()) {
                applyComponent(builder, String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        if (raw.get("flags") instanceof List<?> flags) {
            for (Object flag : flags) {
                if ("minecraft:unbreakable".equals(String.valueOf(flag))) {
                    builder.flag(DataComponentTypes.UNBREAKABLE);
                }
            }
        }
        return builder.build();
    }

    private static Object encodeComponent(Object value) {
        if (value instanceof Key key) {
            return key.asString();
        }
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        return value;
    }

    private static void applyComponent(ItemSpec.Builder builder, String key, Object raw) {
        switch (key) {
            case "minecraft:max_stack_size" ->
                    builder.component(DataComponentTypes.MAX_STACK_SIZE, number(raw).intValue());
            case "minecraft:max_damage" ->
                    builder.component(DataComponentTypes.MAX_DAMAGE, number(raw).intValue());
            case "minecraft:damage" ->
                    builder.component(DataComponentTypes.DAMAGE, number(raw).intValue());
            case "minecraft:enchantment_glint_override" ->
                    builder.component(
                            DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE,
                            Boolean.parseBoolean(String.valueOf(raw)));
            case "minecraft:item_model" ->
                    builder.component(DataComponentTypes.ITEM_MODEL, Key.key(String.valueOf(raw)));
            case "minecraft:tooltip_style" ->
                    builder.component(
                            DataComponentTypes.TOOLTIP_STYLE, Key.key(String.valueOf(raw)));
            default -> {
                // Unknown components are tolerated for forward compatibility and skipped.
            }
        }
    }

    private static Number number(Object raw) {
        if (raw instanceof Number number) {
            return number;
        }
        return Double.valueOf(String.valueOf(raw));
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
        if (!text.arguments().isEmpty()) {
            List<Object> arguments = new ArrayList<>(text.arguments().size());
            for (Arg argument : text.arguments()) {
                Map<String, Object> encoded = new LinkedHashMap<>();
                encoded.put("name", argument.name());
                encoded.put("value", argument.value());
                if (argument.parsed()) {
                    encoded.put("parsed", true);
                }
                arguments.add(encoded);
            }
            value.put("args", arguments);
        }
        return value;
    }

    private static Text readText(Map<?, ?> value) {
        List<Arg> args = readArguments(value);
        if (value.get("key") instanceof String key) {
            return Text.of(MessageKey.of(key), args);
        }
        Object raw = value.get("value");
        if (!(raw instanceof String text)) {
            throw new IllegalArgumentException("text value must be a string");
        }
        return Boolean.TRUE.equals(value.get("parsed"))
                ? Text.parsed(text, args.toArray(Arg[]::new))
                : Text.plain(text);
    }

    private static List<Arg> readArguments(Map<?, ?> value) {
        if (!(value.get("args") instanceof List<?> rawArgs) || rawArgs.isEmpty()) {
            return List.of();
        }
        List<Arg> args = new ArrayList<>(rawArgs.size());
        for (Object rawArg : rawArgs) {
            if (!(rawArg instanceof Map<?, ?> encoded)) {
                throw new IllegalArgumentException("text arguments must be objects");
            }
            Object name = encoded.get("name");
            Object argValue = encoded.get("value");
            if (!(name instanceof String textName) || !(argValue instanceof String textValue)) {
                throw new IllegalArgumentException("text arguments need a name and a value");
            }
            args.add(
                    Boolean.TRUE.equals(encoded.get("parsed"))
                            ? Arg.parsed(textName, textValue)
                            : Arg.string(textName, textValue));
        }
        return List.copyOf(args);
    }

    private static String requiredString(Map<?, ?> value, String key) {
        if (!(value.get(key) instanceof String text)) {
            throw new IllegalArgumentException("missing string field: " + key);
        }
        return text;
    }
}
