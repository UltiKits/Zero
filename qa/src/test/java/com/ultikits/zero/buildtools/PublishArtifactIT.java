package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

/**
 * Verifies the published shape after {@code package}: the flattened POM must be self-contained and
 * the shaded JAR must contain only project classes. Runs in Failsafe because both products exist
 * only after the package phase.
 */
class PublishArtifactIT {

    private static final long MAX_JAR_BYTES = 1024L * 1024L;

    private static final List<String> THIRD_PARTY_PREFIXES =
            List.of(
                    "org/bukkit/",
                    "io/papermc/",
                    "net/kyori/",
                    "com/google/",
                    "org/jetbrains/",
                    "org/apache/",
                    "org/junit/",
                    "org/opentest4j/",
                    "org/apiguardian/",
                    "com/tngtech/",
                    "org/assertj/",
                    "net/bytebuddy/");

    @Test
    void publishedPomIsSelfContained() {
        Path flattened = RepoLayout.flattenedPom();
        assertThat(flattened).as("flatten must generate .flattened-pom.xml").isRegularFile();

        Document document = Poms.parse(flattened);
        var project = Poms.project(document);
        assertThat(Poms.text(project, "groupId")).isEqualTo("com.ultikits");
        assertThat(Poms.text(project, "artifactId")).isEqualTo("UltiKits-Zero-Paper");
        assertThat(Poms.text(project, "version")).isEqualTo(RepoLayout.projectVersion());
        assertThat(Poms.text(project, "url")).isEqualTo("https://github.com/UltiKits/Zero");
        assertThat(project.getElementsByTagName("parent").getLength())
                .as("published POM must not inherit an unpublished parent")
                .isZero();
        assertThat(project.getElementsByTagName("dependencies").getLength())
                .as("published POM must not declare dependencies")
                .isZero();
        assertThat(project.getElementsByTagName("dependency").getLength())
                .as("published POM must not contain dependency elements")
                .isZero();
        assertThat(project.getElementsByTagName("repositories").getLength())
                .as("published POM must not force repositories on consumers")
                .isZero();
    }

    @Test
    void shadedJarContainsOnlyProjectClasses() throws IOException {
        Path jar = RepoLayout.distributionJar();
        assertThat(jar).as("shaded JAR").isRegularFile();
        assertThat(Files.size(jar))
                .as("JAR size budget is 1 MiB")
                .isLessThanOrEqualTo(MAX_JAR_BYTES);

        try (JarFile archive = new JarFile(jar.toFile())) {
            List<String> entries = archive.stream().map(ZipEntry::getName).toList();
            assertThat(entries).contains("META-INF/MANIFEST.MF");

            for (String entry : entries) {
                assertThat(entry)
                        .as("service descriptors are forbidden")
                        .doesNotStartWith("META-INF/services/");
                assertThat(entry)
                        .as("shade must strip embedded Maven metadata")
                        .doesNotStartWith("META-INF/maven/");
                for (String prefix : THIRD_PARTY_PREFIXES) {
                    assertThat(entry)
                            .as("third-party class %s leaked into the JAR", entry)
                            .doesNotStartWith(prefix);
                }
                if (entry.endsWith(".class")) {
                    assertThat(entry)
                            .as("class %s is outside the project namespace", entry)
                            .startsWith("com/ultikits/zero/");
                }
            }
            assertThat(entries.stream().anyMatch(entry -> entry.endsWith("package-info.class")))
                    .as("the reactor modules must contribute their package declarations")
                    .isTrue();
            assertThat(entries)
                    .as("the Paper-family artifact must shade both runtimes and the entry base")
                    .contains(
                            "com/ultikits/zero/platform/paper/PaperPlatform.class",
                            "com/ultikits/zero/platform/paper/ZeroPlugin.class",
                            "com/ultikits/zero/platform/folia/FoliaPlatform.class");

            Manifest manifest = archive.getManifest();
            assertThat(manifest).isNotNull();
            assertThat(manifest.getMainAttributes().getValue("Implementation-Title"))
                    .isEqualTo("UltiKits-Zero-Paper");
            assertThat(manifest.getMainAttributes().getValue("Implementation-Version"))
                    .isEqualTo(RepoLayout.projectVersion());
        }
    }
}
