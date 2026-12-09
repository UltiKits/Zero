package com.ultikits.zero.buildtools;

import java.util.List;

/** Maps a Java package to the eight owned slices used by the architecture and structure gates. */
public final class Slices {

    public static final String ENTRY = "entry";
    public static final String UNASSIGNED = "unassigned";

    /** Slices that own an {@code internal} package; entry is handled separately. */
    public static final List<String> OWNED =
            List.of("runtime", "command", "config", "text", "item", "data", "ui");

    private static final String ROOT = "com.ultikits.zero";

    private Slices() {}

    public static String ofPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return UNASSIGNED;
        }
        if (packageName.equals(ROOT)
                || packageName.equals(ROOT + ".bootstrap")
                || packageName.startsWith(ROOT + ".bootstrap.")) {
            return ENTRY;
        }
        if (!packageName.startsWith(ROOT + ".")) {
            return UNASSIGNED;
        }
        String[] parts = packageName.substring(ROOT.length() + 1).split("\\.");
        return switch (parts[0]) {
            case "kernel", "api", "bukkit" -> {
                if (parts.length >= 2 && parts[1].equals("entry")) {
                    yield ENTRY;
                }
                yield parts.length >= 2 && OWNED.contains(parts[1]) ? parts[1] : UNASSIGNED;
            }
            case "data" -> "data";
            case "platform" -> platformSlice(parts);
            default -> UNASSIGNED;
        };
    }

    private static String platformSlice(String[] parts) {
        if (parts.length < 2) {
            return UNASSIGNED;
        }
        String implementation = parts[1];
        if (implementation.equals("universal")) {
            return parts.length == 2 ? ENTRY : UNASSIGNED;
        }
        if (!implementation.equals("paper") && !implementation.equals("folia")) {
            return UNASSIGNED;
        }
        if (parts.length == 2) {
            // The platform entry package itself is owned by the entry slice.
            return ENTRY;
        }
        return OWNED.contains(parts[2]) ? parts[2] : UNASSIGNED;
    }

    public static String layerOfPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return UNASSIGNED;
        }
        if (packageName.equals(ROOT) || packageName.startsWith(ROOT + ".bootstrap")) {
            return "bootstrap";
        }
        if (!packageName.startsWith(ROOT + ".")) {
            return UNASSIGNED;
        }
        String rest = packageName.substring(ROOT.length() + 1);
        int separator = rest.indexOf('.');
        String first = separator < 0 ? rest : rest.substring(0, separator);
        return switch (first) {
            case "kernel" -> "kernel";
            case "api" -> "api";
            case "data", "bukkit", "platform" -> "platform";
            default -> UNASSIGNED;
        };
    }
}
