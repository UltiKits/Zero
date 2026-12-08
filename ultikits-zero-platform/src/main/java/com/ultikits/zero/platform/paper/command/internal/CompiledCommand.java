package com.ultikits.zero.platform.paper.command.internal;

import java.util.List;
import org.bukkit.command.CommandSender;

/** A compiled command root and its routes. */
record CompiledCommand(
        String name,
        List<String> aliases,
        String permission,
        String description,
        boolean requireOp,
        List<CompiledRoute> routes) {

    int routeCount() {
        return routes.size();
    }

    boolean canSee(CompiledRoute route, CommandSender sender) {
        return (!requireOp || sender.isOp()) && route.canSee(sender);
    }

    List<String> rootNames() {
        List<String> names = new java.util.ArrayList<>(aliases.size() + 1);
        names.add(name);
        names.addAll(aliases);
        return names;
    }
}
