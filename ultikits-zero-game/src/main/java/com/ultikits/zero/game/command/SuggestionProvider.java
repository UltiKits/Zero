package com.ultikits.zero.game.command;

import java.util.List;
import org.bukkit.command.CommandSender;

/**
 * Supplies tab-completion candidates for a custom {@code @Arg(suggest = "...")} key. The provider
 * receives the sender so it can filter by permission or state; it must never touch server state off
 * the main thread.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL}.
 *
 * @since 0.1.0
 */
@FunctionalInterface
public interface SuggestionProvider {

    /** Returns candidates matching the typed prefix; an empty list is valid. */
    List<String> suggest(CommandSender sender, String prefix);
}
