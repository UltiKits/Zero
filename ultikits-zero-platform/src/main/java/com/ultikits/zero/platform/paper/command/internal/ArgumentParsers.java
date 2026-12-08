package com.ultikits.zero.platform.paper.command.internal;

import com.ultikits.zero.game.runtime.Ticks;
import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.text.Text;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Built-in argument parsers; custom types are registered through the builder. */
final class ArgumentParsers {

    private static final Pattern DURATION =
            Pattern.compile("^(\\d+)(ms|s|m|h|d)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TICKS = Pattern.compile("^(\\d+)t?$", Pattern.CASE_INSENSITIVE);

    private ArgumentParsers() {}

    static boolean supports(Class<?> type) {
        return type == String.class
                || type == int.class
                || type == Integer.class
                || type == long.class
                || type == Long.class
                || type == double.class
                || type == Double.class
                || type == float.class
                || type == Float.class
                || type == boolean.class
                || type == Boolean.class
                || type == UUID.class
                || type == Player.class
                || type == OfflinePlayer.class
                || type == World.class
                || type == Material.class
                || type == NamespacedKey.class
                || type == Duration.class
                || type == Ticks.class
                || type == Text.class
                || type.isEnum();
    }

    static boolean isGreedy(Class<?> type) {
        return type == String[].class || type == List.class || type == Text.class;
    }

    static Object parse(Class<?> type, String raw, CommandSender sender, ArgumentType<?> custom) {
        if (custom != null) {
            return custom.parse(raw);
        }
        if (type == String.class) {
            return raw;
        }
        if (type == int.class || type == Integer.class) {
            return Integer.parseInt(raw);
        }
        if (type == long.class || type == Long.class) {
            return Long.parseLong(raw);
        }
        if (type == double.class || type == Double.class) {
            return Double.parseDouble(raw);
        }
        if (type == float.class || type == Float.class) {
            return Float.parseFloat(raw);
        }
        if (type == boolean.class || type == Boolean.class) {
            String value = raw.toLowerCase(Locale.ROOT);
            if (value.equals("true")
                    || value.equals("on")
                    || value.equals("yes")
                    || value.equals("1")) {
                return true;
            }
            if (value.equals("false")
                    || value.equals("off")
                    || value.equals("no")
                    || value.equals("0")) {
                return false;
            }
            throw new IllegalArgumentException("Expected true or false, got '" + raw + "'");
        }
        if (type == UUID.class) {
            return UUID.fromString(raw);
        }
        if (type == Player.class) {
            Player player = Bukkit.getPlayer(raw);
            if (player == null) {
                throw new IllegalArgumentException("Player '" + raw + "' is not online");
            }
            return player;
        }
        if (type == OfflinePlayer.class) {
            return Bukkit.getOfflinePlayer(raw);
        }
        if (type == World.class) {
            World world = Bukkit.getWorld(raw);
            if (world == null) {
                throw new IllegalArgumentException("World '" + raw + "' does not exist");
            }
            return world;
        }
        if (type == Material.class) {
            Material material = Material.matchMaterial(raw);
            if (material == null) {
                throw new IllegalArgumentException("Unknown material '" + raw + "'");
            }
            return material;
        }
        if (type == NamespacedKey.class) {
            NamespacedKey key = NamespacedKey.fromString(raw);
            if (key == null) {
                throw new IllegalArgumentException("Invalid key '" + raw + "'");
            }
            return key;
        }
        if (type == Duration.class) {
            Matcher matcher = DURATION.matcher(raw);
            if (!matcher.matches()) {
                throw new IllegalArgumentException(
                        "Expected a duration such as 10s or 5m, got '" + raw + "'");
            }
            long amount = Long.parseLong(matcher.group(1));
            String unit =
                    matcher.group(2) == null ? "s" : matcher.group(2).toLowerCase(Locale.ROOT);
            return switch (unit) {
                case "ms" -> Duration.ofMillis(amount);
                case "s" -> Duration.ofSeconds(amount);
                case "m" -> Duration.ofMinutes(amount);
                case "h" -> Duration.ofHours(amount);
                default -> Duration.ofDays(amount);
            };
        }
        if (type == Ticks.class) {
            Matcher matcher = TICKS.matcher(raw);
            if (!matcher.matches()) {
                throw new IllegalArgumentException("Expected ticks such as 20t, got '" + raw + "'");
            }
            return Ticks.of(Long.parseLong(matcher.group(1)));
        }
        if (type == Text.class) {
            return Text.plain(raw);
        }
        if (type.isEnum()) {
            return parseEnum(type, raw);
        }
        throw new IllegalArgumentException("Unsupported argument type: " + type.getSimpleName());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object parseEnum(Class<?> type, String raw) {
        return Arrays.stream(((Class<? extends Enum>) type).getEnumConstants())
                .filter(constant -> constant.name().equalsIgnoreCase(raw))
                .findFirst()
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        "Expected one of "
                                                + Arrays.toString(
                                                        ((Class<? extends Enum>) type)
                                                                .getEnumConstants())));
    }
}
