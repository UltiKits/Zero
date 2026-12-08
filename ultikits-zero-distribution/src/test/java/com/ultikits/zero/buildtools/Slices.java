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
        if (parts.length == 0) {
            return ENTRY;
        }
        // platform.paper.<slice> and platform.data.<backend> both carry their slice in a
        // different position than kernel.<slice> and game.<slice>.
        if (parts[0].equals("platform")) {
            if (parts.length >= 2 && parts[1].equals("data")) {
                return "data";
            }
            if (parts.length >= 3 && parts[1].equals("paper") && OWNED.contains(parts[2])) {
                return parts[2];
            }
            return UNASSIGNED;
        }
        if ((parts[0].equals("kernel") || parts[0].equals("game"))
                && parts.length >= 2
                && OWNED.contains(parts[1])) {
            return parts[1];
        }
        return UNASSIGNED;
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
        String layer = separator < 0 ? rest : rest.substring(0, separator);
        return layer;
    }
}
