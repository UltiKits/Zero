package com.ultikits.zero.game.command;

import java.util.List;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * The execution context handed to a command method that declares a context parameter. It exposes
 * the sender, the matched route and the raw arguments without leaking the server command
 * implementation.
 *
 * <p>Thread affinity: {@link com.ultikits.zero.kernel.runtime.spi.Affinity#GLOBAL} unless the route
 * is annotated with {@link com.ultikits.zero.kernel.command.annotation.Async}.
 *
 * @since 0.1.0
 */
public final class CommandContext {

    private final CommandSender sender;
    private final Player player;
    private final String label;
    private final String route;
    private final List<String> rawArgs;

    public CommandContext(
            CommandSender sender, Player player, String label, String route, List<String> rawArgs) {
        this.sender = sender;
        this.player = player;
        this.label = label;
        this.route = route;
        this.rawArgs = List.copyOf(rawArgs);
    }

    /** The sender, which may be the console or a command block. */
    public CommandSender sender() {
        return sender;
    }

    /** The player sender, or {@code null} for non-player senders. */
    public Player player() {
        return player;
    }

    /** The label used to invoke the root command. */
    public String label() {
        return label;
    }

    /** The matched route, for example {@code buy}. */
    public String route() {
        return route;
    }

    /** The raw arguments after the matched route. */
    public List<String> rawArgs() {
        return rawArgs;
    }

    /** The raw arguments joined by spaces. */
    public String rawInput() {
        return String.join(" ", rawArgs);
    }
}
