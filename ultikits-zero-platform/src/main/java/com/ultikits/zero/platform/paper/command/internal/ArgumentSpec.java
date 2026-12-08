package com.ultikits.zero.platform.paper.command.internal;

import com.ultikits.zero.kernel.command.ArgumentType;
import com.ultikits.zero.kernel.text.Text;
import java.util.List;
import org.bukkit.command.CommandSender;

/** One declared route argument and its parser. */
record ArgumentSpec(
        String name,
        Class<?> type,
        boolean optional,
        boolean greedy,
        String defaultValue,
        String suggest,
        ArgumentType<?> custom) {

    Object parse(List<String> rawValues, CommandSender sender) {
        if (greedy) {
            if (type == String[].class) {
                return rawValues.toArray(String[]::new);
            }
            if (type == Text.class) {
                return Text.plain(String.join(" ", rawValues));
            }
            if (type == List.class) {
                return List.copyOf(rawValues);
            }
            throw new IllegalArgumentException(
                    "Greedy arguments need String[], List<String> or Text");
        }
        String raw = rawValues.isEmpty() ? defaultValue : rawValues.get(0);
        return ArgumentParsers.parse(type, raw, sender, custom);
    }
}
