package com.ultikits.zero.platform.paper.command.internal;

import java.util.List;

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

    List<String> rootNames() {
        List<String> names = new java.util.ArrayList<>(aliases.size() + 1);
        names.add(name);
        names.addAll(aliases);
        return names;
    }
}
