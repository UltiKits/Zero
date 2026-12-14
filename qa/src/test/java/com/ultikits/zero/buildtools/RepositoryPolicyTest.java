package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Governance documents, contract package documentation, error catalog and debt ledger. */
class RepositoryPolicyTest {

    private static final List<String> CONTRACT_PACKAGES =
            List.of(
                    "kernel.runtime",
                    "kernel.runtime.spi",
                    "kernel.command",
                    "kernel.command.annotation",
                    "kernel.config",
                    "kernel.config.spi",
                    "kernel.text",
                    "kernel.text.spi",
                    "kernel.data",
                    "api.runtime",
                    "api.runtime.execution",
                    "api.runtime.selection",
                    "api.runtime.signal",
                    "api.runtime.listener",
                    "api.runtime.spi",
                    "api.entry",
                    "api.command",
                    "api.command.spi",
                    "api.config.spi",
                    "api.text",
                    "api.item",
                    "api.item.spi",
                    "api.ui",
                    "api.ui.spi");

    private static final List<String> PLATFORM_ENTRY_PACKAGES =
            List.of("platform.paper", "platform.folia");

    private static final List<String> ADR_FILES =
            List.of(
                    "0001-four-layers-and-eight-slices.md",
                    "0002-adventure-as-text-vocabulary.md",
                    "0003-controlled-platform-types.md",
                    "0004-one-artifact-four-modules.md",
                    "0005-zero-baseline-and-rules-as-code.md",
                    "0006-bootstrap-internal-access.md",
                    "0007-data-slice-and-async-json.md",
                    "0008-ui-dialog-and-item-mechanism.md",
                    "0009-release-and-publishing.md",
                    "0010-api-budget-and-v02-surface.md",
                    "0011-0.4.0-entry-surface-and-policy-additions.md",
                    "0012-rule-inventory-and-package-map.md",
                    "0013-ten-modules-three-artifacts.md",
                    "0014-platform-spi-and-explicit-injection.md",
                    "0015-platform-entry-interfaces.md",
                    "0016-zeroplugin-default-scan.md",
                    "0017-selection-api.md",
                    "0018-signal-api.md",
                    "0019-progressive-adoption.md",
                    "0020-temporary-listener-api.md",
                    "0021-execution-contexts.md");

    private static final List<String> REQUIRED_DOCUMENTS =
            List.of(
                    "README.md",
                    "README.zh-CN.md",
                    "PROJECT.md",
                    "COMPATIBILITY.md",
                    "CONTRIBUTING.md",
                    "CHANGELOG.md",
                    "LICENSE",
                    "docs/README.md",
                    "docs/ultikits-zero-design.md",
                    "docs/adr/README.md",
                    "docs/architecture/current-tree.md",
                    "docs/architecture/owners.md",
                    "docs/architecture/rules.md",
                    "docs/architecture/debt.md",
                    "docs/error-codes/README.md",
                    "docs/migration/ultitools.md",
                    "docs/cookbook.md",
                    "docs/deprecation.md",
                    "docs/quickstart.md");

    private static final Pattern VERSION = Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+).*$");

    @Test
    void contractPackagesCarryDocumentation() throws IOException {
        for (String contractPackage : CONTRACT_PACKAGES) {
            Path packageInfo = packageInfo(contractPackage);
            assertThat(packageInfo).as("package-info for %s", contractPackage).isRegularFile();
            String content = Files.readString(packageInfo, StandardCharsets.UTF_8);
            assertThat(content)
                    .as(
                            "%s must document audience, lifecycle, thread affinity and API status",
                            contractPackage)
                    .contains("Audience:", "Lifecycle:", "Thread affinity:", "API status:")
                    .containsPattern("@since \\d+\\.\\d+\\.\\d+");
            assertThat(content)
                    .as("%s must declare a known API status", contractPackage)
                    .containsPattern("API status: (experimental|provisional|stable)");
        }

        for (String contractPackage : PLATFORM_ENTRY_PACKAGES) {
            String module = "paper";
            Path packageInfo =
                    RepoLayout.mainJavaDir(module)
                            .resolve("com/ultikits/zero")
                            .resolve(contractPackage.replace('.', '/'))
                            .resolve("package-info.java");
            assertThat(packageInfo).as("package-info for %s", contractPackage).isRegularFile();
            String content = Files.readString(packageInfo, StandardCharsets.UTF_8);
            assertThat(content)
                    .as(
                            "%s must document audience, lifecycle, thread affinity and API status",
                            contractPackage)
                    .contains("Audience:", "Lifecycle:", "Thread affinity:", "API status:")
                    .containsPattern("API status: (experimental|provisional|stable)")
                    .containsPattern("@since \\d+\\.\\d+\\.\\d+");
        }

        Set<String> kernelPackages = packageInfoPackages("kernel");
        Set<String> apiPackages = packageInfoPackages("api");
        assertThat(kernelPackages)
                .containsExactlyInAnyOrderElementsOf(
                        CONTRACT_PACKAGES.stream()
                                .filter(name -> name.startsWith("kernel."))
                                .sorted()
                                .toList());
        assertThat(apiPackages)
                .containsExactlyInAnyOrderElementsOf(
                        CONTRACT_PACKAGES.stream()
                                .filter(name -> name.startsWith("api."))
                                .sorted()
                                .toList());
    }

    @Test
    void requiredGovernanceDocumentsExist() throws IOException {
        for (String document : REQUIRED_DOCUMENTS) {
            assertThat(RepoLayout.root().resolve(document))
                    .as("required document %s", document)
                    .isRegularFile();
        }
        // Every release that has a note keeps it; the current version must have one. A new release
        // is therefore required to file its notes without editing this list.
        Path releases = RepoLayout.docsDir().resolve("releases");
        assertThat(releases).as("release notes directory").isDirectory();
        List<Path> notes;
        try (var stream = Files.list(releases)) {
            notes =
                    stream.filter(path -> path.getFileName().toString().endsWith(".md"))
                            .sorted()
                            .toList();
        }
        assertThat(notes).as("release notes must be filed for every released version").isNotEmpty();
        for (Path note : notes) {
            assertThat(Files.readString(note, StandardCharsets.UTF_8))
                    .as("release note %s", note.getFileName())
                    .isNotBlank();
        }
        assertThat(releases.resolve(RepoLayout.projectVersion() + ".md"))
                .as("release notes for the current version")
                .isRegularFile();
    }

    @Test
    void adrRecordsHaveRequiredSections() throws IOException {
        Path adrDirectory = RepoLayout.docsDir().resolve("adr");
        for (String adrFile : ADR_FILES) {
            Path record = adrDirectory.resolve(adrFile);
            assertThat(record).as("ADR %s", adrFile).isRegularFile();
            String content = Files.readString(record, StandardCharsets.UTF_8);
            assertThat(content)
                    .as("%s must use the repository ADR template", adrFile)
                    .contains("## 背景", "## 决策", "## 后果", "## 替代方案", "## 复核日期", "- 状态：", "- 日期：");
            assertThat(content)
                    .as("%s must link the seed design", adrFile)
                    .contains("ultikits-zero-design.md");
        }
        String index = Files.readString(adrDirectory.resolve("README.md"), StandardCharsets.UTF_8);
        for (String adrFile : ADR_FILES) {
            assertThat(index).as("ADR index must link %s", adrFile).contains(adrFile);
        }
    }

    @Test
    void errorCodeCatalogIsConsistent() throws IOException {
        Path catalog = RepoLayout.docsDir().resolve("error-codes/README.md");
        assertThat(catalog).isRegularFile();
        List<CatalogRow> rows = catalogRows(catalog);
        assertThat(rows).as("catalog must contain the reserved codes").isNotEmpty();

        Set<String> codes = new LinkedHashSet<>();
        for (CatalogRow row : rows) {
            assertThat(row.code()).as("code format").matches("ZERO-\\d{4}");
            assertThat(codes.add(row.code())).as("duplicate code %s", row.code()).isTrue();
            int segment = row.code().charAt("ZERO-".length()) - '0';
            assertThat(segment).as("segment of %s", row.code()).isBetween(1, 5);
            assertThat(row.status()).as("status of %s", row.code()).isIn("planned", "active");
            assertThat(row.summary()).as("summary of %s", row.code()).isNotBlank();
            assertThat(row.trigger()).as("trigger of %s", row.code()).isNotBlank();
            assertThat(row.fix()).as("fix of %s", row.code()).isNotBlank();
            if (row.status().equals("active")) {
                assertThat(row.test())
                        .as("active code %s must reference a test", row.code())
                        .containsPattern("\\w+(Test|IT)");
            }
        }

        Pattern literal = Pattern.compile("ZERO-(\\d{4})");
        for (SourceFile file : SourceRules.repository().scan().files()) {
            Matcher matcher = literal.matcher(file.strippedText());
            while (matcher.find()) {
                String emitted = "ZERO-" + matcher.group(1);
                assertThat(codes)
                        .as(
                                "%s emits %s but the catalog does not list it",
                                file.relativePath(), emitted)
                        .contains(emitted);
            }
        }
    }

    @Test
    void debtLedgerIsValidAndNotExpired() throws IOException {
        Path ledger = RepoLayout.docsDir().resolve("architecture/debt.md");
        assertThat(ledger).isRegularFile();
        List<DebtRow> rows = debtRows(ledger);
        assertThat(rows).isNotNull();
        String currentVersion = RepoLayout.projectVersion().replace("-SNAPSHOT", "");
        Set<String> ids = new LinkedHashSet<>();
        for (DebtRow row : rows) {
            assertThat(ids.add(row.id())).as("duplicate debt id %s", row.id()).isTrue();
            assertThat(row.id()).matches("DEBT-Z\\d{3}");
            assertThat(row.rule()).matches("(ARCH|GOV)-Z\\d{2}");
            assertThat(row.object()).isNotBlank();
            assertThat(row.reason()).isNotBlank();
            assertThat(row.owner()).isNotBlank();
            assertThat(row.created()).isNotBlank();
            assertThat(row.exitCondition()).isNotBlank();
            assertThat(compareVersions(row.expires(), currentVersion))
                    .as("%s expired at %s (current %s)", row.id(), row.expires(), currentVersion)
                    .isGreaterThan(0);
        }
    }

    private static Path packageInfo(String contractPackage) {
        String layer = contractPackage.substring(0, contractPackage.indexOf('.'));
        String module = layer.equals("kernel") ? "kernel" : "api";
        return RepoLayout.mainJavaDir(module)
                .resolve("com/ultikits/zero")
                .resolve(contractPackage.replace('.', '/'))
                .resolve("package-info.java");
    }

    private static Set<String> packageInfoPackages(String module) throws IOException {
        Path root = RepoLayout.mainJavaDir(module);
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(path -> path.getFileName().toString().equals("package-info.java"))
                    .map(
                            path -> {
                                Path relativeParent = root.relativize(path).getParent();
                                String packageName = relativeParent.toString().replace('/', '.');
                                String prefix = "com.ultikits.zero.";
                                return packageName.startsWith(prefix)
                                        ? packageName.substring(prefix.length())
                                        : packageName;
                            })
                    .collect(java.util.stream.Collectors.toSet());
        }
    }

    private static List<CatalogRow> catalogRows(Path catalog) throws IOException {
        List<CatalogRow> rows = new ArrayList<>();
        for (String[] cells : tableRows(catalog, "ZERO-")) {
            if (cells.length < 6) {
                continue;
            }
            rows.add(
                    new CatalogRow(
                            stripCode(cells[0]),
                            cells[1].toLowerCase(Locale.ROOT),
                            cells[2],
                            cells[3],
                            cells[4],
                            cells[5]));
        }
        return rows;
    }

    private static List<DebtRow> debtRows(Path ledger) throws IOException {
        List<DebtRow> rows = new ArrayList<>();
        for (String[] cells : tableRows(ledger, "DEBT-Z")) {
            if (cells.length < 8) {
                continue;
            }
            rows.add(
                    new DebtRow(
                            stripCode(cells[0]),
                            cells[1],
                            cells[2],
                            cells[3],
                            cells[4],
                            cells[5],
                            cells[6],
                            cells[7]));
        }
        return rows;
    }

    private static List<String[]> tableRows(Path file, String firstCellPrefix) throws IOException {
        List<String[]> rows = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String trimmed = line.strip();
            if (!trimmed.startsWith("|") || !trimmed.endsWith("|")) {
                continue;
            }
            String[] cells = trimmed.substring(1, trimmed.length() - 1).split("\\|", -1);
            for (int index = 0; index < cells.length; index++) {
                cells[index] = cells[index].strip();
            }
            if (cells.length > 0 && stripCode(cells[0]).startsWith(firstCellPrefix)) {
                rows.add(cells);
            }
        }
        return rows;
    }

    private static String stripCode(String cell) {
        return cell.replace("`", "").strip();
    }

    private static int compareVersions(String left, String right) {
        int[] leftParts = versionParts(left);
        int[] rightParts = versionParts(right);
        for (int index = 0; index < 3; index++) {
            int comparison = Integer.compare(leftParts[index], rightParts[index]);
            if (comparison != 0) {
                return comparison;
            }
        }
        return 0;
    }

    private static int[] versionParts(String value) {
        Matcher matcher = VERSION.matcher(value);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Not a semantic version: " + value);
        }
        return new int[] {
            Integer.parseInt(matcher.group(1)),
            Integer.parseInt(matcher.group(2)),
            Integer.parseInt(matcher.group(3))
        };
    }

    private record CatalogRow(
            String code, String status, String summary, String trigger, String fix, String test) {}

    private record DebtRow(
            String id,
            String rule,
            String object,
            String reason,
            String owner,
            String created,
            String expires,
            String exitCondition) {}
}
