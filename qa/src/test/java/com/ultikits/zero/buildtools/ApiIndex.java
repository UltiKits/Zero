package com.ultikits.zero.buildtools;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Generates and checks the public API index. The index is the single source of truth for which
 * types are public API, their status and their {@code @since}; a committed copy must match the
 * sources, and a public type without a Javadoc {@code @since} fails the gate.
 */
public final class ApiIndex {

    public static final int MAX_TYPES = 100;

    /** The closed platform-type allowlist from ADR-0003. */
    public static final java.util.List<String> PLATFORM_TYPES =
            java.util.List.of(
                    "org.bukkit.entity.Player",
                    "org.bukkit.command.CommandSender",
                    "org.bukkit.inventory.ItemStack",
                    "org.bukkit.Location",
                    "org.bukkit.World",
                    "org.bukkit.entity.Entity",
                    "org.bukkit.Material",
                    "org.bukkit.NamespacedKey",
                    "org.bukkit.plugin.Plugin",
                    "io.papermc.paper.datacomponent.DataComponentType",
                    "net.kyori.adventure.text.Component",
                    "net.kyori.adventure.audience.Audience",
                    "org.bukkit.entity.EntityType",
                    "org.bukkit.Chunk",
                    "org.bukkit.event.Event",
                    "org.bukkit.event.EventPriority");

    private static final String ROOT = "com.ultikits.zero";
    private static final Pattern PUBLIC_TYPE =
            Pattern.compile(
                    "(?m)^public\\s+(?:(?:abstract|final|sealed|non-sealed|strictfp)\\s+)*(class|interface|enum|record)\\s+(\\w+)");
    private static final Pattern PUBLIC_ANNOTATION =
            Pattern.compile("(?m)^public\\s+@interface\\s+(\\w+)");
    private static final Pattern SINCE = Pattern.compile("@since\\s+([\\w.\\-]+)");
    private static final Pattern API_STATUS = Pattern.compile("API status:\\s*(\\w+)");
    private static final Set<String> INDEXED_LAYERS =
            Set.of("kernel", "api", "bootstrap", "unassigned");

    /**
     * Public platform entry packages. Every other public type in the platform layer is a
     * configuration error: adapters stay package-private or live in {@code .internal}.
     */
    public static final Set<String> PLATFORM_ENTRY_PACKAGES =
            Set.of(ROOT + ".platform.paper", ROOT + ".platform.folia");

    private ApiIndex() {}

    public static Path committedPath() {
        return RepoLayout.root().resolve("compatibility/api-index.json");
    }

    public static String render() {
        return Json.write(build());
    }

    public static Map<String, Object> build() {
        List<TypeEntry> entries = collect();
        entries.sort(Comparator.comparing(TypeEntry::fullyQualifiedName));
        Map<String, Object> index = new LinkedHashMap<>();
        index.put("schemaVersion", 1);
        index.put("project", "UltiKits-Zero");
        index.put("version", RepoLayout.projectVersion());
        index.put("typeCount", entries.size());
        index.put("maxTypes", MAX_TYPES);
        index.put("platformTypes", PLATFORM_TYPES);
        List<Object> types = new ArrayList<>();
        for (TypeEntry entry : entries) {
            Map<String, Object> type = new LinkedHashMap<>();
            type.put("name", entry.fullyQualifiedName());
            type.put("simpleName", entry.simpleName());
            type.put("kind", entry.kind());
            type.put("package", entry.packageName());
            type.put("layer", Slices.layerOfPackage(entry.packageName()));
            type.put("slice", Slices.ofPackage(entry.packageName()));
            type.put("status", entry.status());
            type.put("since", entry.since());
            types.add(type);
        }
        index.put("types", types);
        return index;
    }

    public static List<TypeEntry> collect() {
        Map<String, String> packageStatuses = packageStatuses();
        List<SourceFile> files = SourceRules.repository().scan().files();
        List<TypeEntry> entries = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        for (SourceFile file : files) {
            String packageName = file.packageName();
            if (packageName.isEmpty() || !packageName.startsWith(ROOT)) {
                continue;
            }
            if (packageName.contains(".internal")) {
                // Public members of .internal exist so the composition root can construct them;
                // they are deliberately outside the API index (ADR-0006).
                continue;
            }
            List<Declaration> declarations = new ArrayList<>();
            Matcher types = PUBLIC_TYPE.matcher(file.strippedText());
            while (types.find()) {
                declarations.add(new Declaration(types.start(), types.group(1), types.group(2)));
            }
            Matcher annotations = PUBLIC_ANNOTATION.matcher(file.strippedText());
            while (annotations.find()) {
                declarations.add(
                        new Declaration(annotations.start(), "annotation", annotations.group(1)));
            }
            if (declarations.isEmpty()) {
                continue;
            }

            String layer = Slices.layerOfPackage(packageName);
            boolean platformEntry =
                    layer.equals("platform") && PLATFORM_ENTRY_PACKAGES.contains(packageName);
            if (layer.equals("platform") && !platformEntry) {
                throw new IllegalStateException(
                        file.relativePath()
                                + " declares a public type in the platform layer outside an entry"
                                + " package; adapters must stay package-private or move into"
                                + " .internal");
            }
            if (!platformEntry && !INDEXED_LAYERS.contains(layer)) {
                throw new IllegalStateException(
                        file.relativePath()
                                + " declares a public type in an unexpected layer: "
                                + layer);
            }

            String source = file.source();
            for (Declaration declaration : declarations) {
                addEntry(
                        file,
                        source,
                        declaration.start(),
                        declaration.kind(),
                        declaration.simpleName(),
                        packageStatuses,
                        entries,
                        seen);
            }
        }

        if (entries.size() > MAX_TYPES) {
            throw new IllegalStateException(
                    "public API has " + entries.size() + " types; the budget is " + MAX_TYPES);
        }
        return entries;
    }

    private static void addEntry(
            SourceFile file,
            String source,
            int start,
            String kind,
            String simpleName,
            Map<String, String> packageStatuses,
            List<TypeEntry> entries,
            Set<String> seen) {
        String packageName = file.packageName();
        String fqn = packageName + "." + simpleName;
        if (!seen.add(fqn)) {
            throw new IllegalStateException("duplicate public type in the index: " + fqn);
        }
        String javadoc = precedingJavadoc(source, start);
        if (javadoc == null) {
            throw new IllegalStateException(fqn + " has no Javadoc block");
        }
        Matcher since = SINCE.matcher(javadoc);
        if (!since.find()) {
            throw new IllegalStateException(fqn + " has no @since tag in its Javadoc");
        }
        String status = packageStatuses.getOrDefault(packageName, "experimental");
        entries.add(
                new TypeEntry(
                        fqn,
                        simpleName,
                        kind,
                        packageName,
                        status.toLowerCase(Locale.ROOT),
                        since.group(1)));
    }

    private static String precedingJavadoc(String source, int declarationStart) {
        int start = source.lastIndexOf("/**", declarationStart);
        if (start < 0) {
            return null;
        }
        int end = source.indexOf("*/", start);
        if (end < 0 || end > declarationStart) {
            return null;
        }
        if (source.substring(end + 2, declarationStart).contains(";")) {
            return null;
        }
        return source.substring(start, end + 2);
    }

    private static Map<String, String> packageStatuses() {
        Map<String, String> statuses = new LinkedHashMap<>();
        for (SourceFile file : SourceRules.repository().scan().files()) {
            if (!file.relativePath().endsWith("package-info.java")) {
                continue;
            }
            Matcher matcher = API_STATUS.matcher(file.source());
            if (matcher.find()) {
                statuses.put(file.packageName(), matcher.group(1));
            } else if (file.packageName().equals(ROOT)) {
                statuses.put(file.packageName(), "experimental");
            }
        }
        return statuses;
    }

    private record Declaration(int start, String kind, String simpleName) {}

    public record TypeEntry(
            String fullyQualifiedName,
            String simpleName,
            String kind,
            String packageName,
            String status,
            String since) {}
}
