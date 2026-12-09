package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Keeps the release-facing documents on the same version and access-mode facts. */
class DocumentationConsistencyTest {

    @Test
    void publicDocumentsUseTheCurrentVersionAndBaseline() throws IOException {
        String version = RepoLayout.projectVersion();
        String readme = read("README.md");
        String compat = read("COMPATIBILITY.md");
        String rules = read("docs/architecture/rules.md");
        String errors = read("docs/error-codes/README.md");
        String debt = read("docs/architecture/debt.md");

        assertThat(readme).contains(version).doesNotContain("M4 in progress");
        assertThat(compat).contains("Baseline: `" + version + "`");
        assertThat(rules).contains("Baseline: `" + version + "`");
        assertThat(errors).contains("Baseline: `" + version + "`");
        assertThat(debt).contains("Baseline: `" + version + "`");
        assertThat(readme).doesNotContain("M0 (current)").doesNotContain("five decisions");
        assertThat(rules).doesNotContain("rule budget is 20");
    }

    @Test
    void accessModeAndApiVersionAreConsistent() throws IOException {
        assertThat(read("README.md")).contains("api-version: '1.21'");
        assertThat(read("COMPATIBILITY.md")).contains("| Minecraft API version | `1.21`");
        assertThat(read("examples/zero-demo/src/main/resources/plugin.yml"))
                .contains("api-version: '1.21'");
        assertThat(read("docs/releases/" + RepoLayout.projectVersion() + ".md")).isNotBlank();
    }

    @Test
    void adrIndexAndMigrationDocumentArePresent() throws IOException {
        String index = read("docs/adr/README.md");
        assertThat(index).contains("0007-data-slice-and-async-json.md");
        assertThat(index).contains("0008-ui-dialog-and-item-mechanism.md");
        assertThat(index).contains("0009-release-and-publishing.md");
        assertThat(index).contains("0010-api-budget-and-v02-surface.md");
        assertThat(index).contains("0013-ten-modules-three-artifacts.md");
        assertThat(index).contains("0014-platform-spi-and-explicit-injection.md");
        assertThat(read("docs/migration/ultitools.md")).contains("Entity<String>");
        assertThat(read("docs/deprecation.md")).contains("0.2.0");
    }

    private static String read(String relative) throws IOException {
        Path path = RepoLayout.root().resolve(relative);
        assertThat(path).as("documentation file %s", relative).isRegularFile();
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
