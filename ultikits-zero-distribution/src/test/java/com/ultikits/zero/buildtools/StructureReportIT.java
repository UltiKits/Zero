package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

/**
 * Generates the human- and machine-readable structure reports required by the design. The report
 * itself is advisory; every violation it would list is already a hard failure in another gate.
 */
class StructureReportIT {

    @Test
    void writesStructureReports() throws IOException {
        SourceRules.Scan scan = SourceRules.repository().scan();
        assertThat(scan.violations())
                .as("structure report must not hide source violations: %s", scan.messages())
                .isEmpty();

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("schemaVersion", 1);
        report.put("project", "UltiKits-Zero");
        report.put("version", RepoLayout.projectVersion());
        report.put("modules", groupedStats(scan, SourceFile::module));
        report.put("layers", groupedStats(scan, file -> Slices.layerOfPackage(file.packageName())));
        report.put("slices", groupedStats(scan, file -> Slices.ofPackage(file.packageName())));
        report.put("contractPackages", contractPackageCount(scan));
        report.put("violations", scan.messages());
        report.put("artifact", artifactStats());

        Path target = RepoLayout.distributionTarget();
        Files.createDirectories(target);
        Path markdown = target.resolve("structure-report.md");
        Path json = target.resolve("structure-report.json");
        Files.writeString(markdown, toMarkdown(report), StandardCharsets.UTF_8);
        Files.writeString(json, Json.write(report), StandardCharsets.UTF_8);

        assertThat(markdown).isRegularFile();
        assertThat(json).isRegularFile();
    }

    private static Map<String, Object> groupedStats(
            SourceRules.Scan scan, Function<SourceFile, String> classifier) {
        Map<String, int[]> counters = new TreeMap<>();
        for (SourceFile file : scan.files()) {
            String group = classifier.apply(file);
            if (group == null || group.equals(Slices.UNASSIGNED) || group.equals("fixtures")) {
                continue;
            }
            int[] counter = counters.computeIfAbsent(group, ignored -> new int[2]);
            counter[0]++;
            counter[1] += file.lineCount();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        counters.forEach(
                (group, counter) -> {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("files", counter[0]);
                    entry.put("lines", counter[1]);
                    result.put(group, entry);
                });
        return result;
    }

    private static int contractPackageCount(SourceRules.Scan scan) {
        List<String> contractLayers = List.of("kernel", "game");
        int count = 0;
        for (SourceFile file : scan.files()) {
            if (file.relativePath().endsWith("package-info.java")
                    && contractLayers.contains(Slices.layerOfPackage(file.packageName()))) {
                count++;
            }
        }
        return count;
    }

    private static Map<String, Object> artifactStats() throws IOException {
        Path jar = RepoLayout.distributionJar();
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("jarBytes", Files.size(jar));
        try (JarFile archive = new JarFile(jar.toFile())) {
            stats.put("jarEntries", archive.size());
        }
        stats.put("jarWithinBudget", Files.size(jar) <= 1024L * 1024L);

        Document flattened = Poms.parse(RepoLayout.flattenedPom());
        stats.put(
                "publishedDependencies",
                Poms.project(flattened).getElementsByTagName("dependency").getLength());
        return stats;
    }

    @SuppressWarnings("unchecked")
    private static String toMarkdown(Map<String, Object> report) {
        StringBuilder markdown = new StringBuilder();
        markdown.append("# UltiKits Zero structure report\n\n");
        markdown.append("- Project: ").append(report.get("project")).append('\n');
        markdown.append("- Version: ").append(report.get("version")).append('\n');
        markdown.append("- Contract packages: ")
                .append(report.get("contractPackages"))
                .append('\n');
        markdown.append("- Violations: ")
                .append(((List<?>) report.get("violations")).size())
                .append('\n');
        for (String section : List.of("modules", "layers", "slices")) {
            markdown.append("\n## ")
                    .append(Character.toUpperCase(section.charAt(0)))
                    .append(section.substring(1))
                    .append("\n\n");
            markdown.append("| Name | Files | Lines |\n| --- | ---: | ---: |\n");
            Map<String, Object> groups = (Map<String, Object>) report.get(section);
            for (Map.Entry<String, Object> group : groups.entrySet()) {
                Map<String, Object> stats = (Map<String, Object>) group.getValue();
                markdown.append("| ")
                        .append(group.getKey())
                        .append(" | ")
                        .append(stats.get("files"))
                        .append(" | ")
                        .append(stats.get("lines"))
                        .append(" |\n");
            }
        }
        Map<String, Object> artifact = (Map<String, Object>) report.get("artifact");
        markdown.append("\n## Artifact\n\n");
        markdown.append("| Metric | Value |\n| --- | ---: |\n");
        for (Map.Entry<String, Object> entry : artifact.entrySet()) {
            markdown.append("| ")
                    .append(entry.getKey())
                    .append(" | ")
                    .append(entry.getValue())
                    .append(" |\n");
        }
        List<?> violations = (List<?>) report.get("violations");
        if (!violations.isEmpty()) {
            markdown.append("\n## Violations\n\n");
            for (Object violation : new ArrayList<>(violations)) {
                markdown.append("- `").append(violation).append("`\n");
            }
        }
        return markdown.toString();
    }
}
