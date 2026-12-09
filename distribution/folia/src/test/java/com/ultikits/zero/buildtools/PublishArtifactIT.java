package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Verifies the published shape of the Folia artifact: a self-contained POM and a shaded JAR that
 * contains only project classes and only the Folia platform family.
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
                    "org/yaml/",
                    "org/apache/",
                    "org/junit/",
                    "org/assertj/",
                    "org/mockbukkit/",
                    "net/bytebuddy/");

    @Test
    void publishedPomIsSelfContained() throws Exception {
        Path flattened = Path.of(System.getProperty("zero.flattened.pom"));
        assertThat(flattened).as("flatten must generate .flattened-pom.xml").isRegularFile();

        Document document =
                DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(flattened.toFile());
        Element project = document.getDocumentElement();
        assertThat(text(project, "groupId")).isEqualTo("com.ultikits");
        assertThat(text(project, "artifactId")).isEqualTo("UltiKits-Zero-Folia");
        assertThat(text(project, "version")).isEqualTo(System.getProperty("zero.project.version"));
        assertThat(text(project, "url")).isEqualTo("https://github.com/UltiKits/Zero");
        assertThat(project.getElementsByTagName("parent").getLength())
                .as("published POM must not inherit an unpublished parent")
                .isZero();
        assertThat(project.getElementsByTagName("dependencies").getLength())
                .as("published POM must not declare dependencies")
                .isZero();
        assertThat(project.getElementsByTagName("repositories").getLength())
                .as("published POM must not force repositories on consumers")
                .isZero();
    }

    @Test
    void shadedJarIsIsolatedToThePlatform() throws IOException {
        Path jar = Path.of(System.getProperty("zero.distribution.jar"));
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
            assertThat(entries)
                    .as("the artifact must shade the Folia platform")
                    .contains(
                            "com/ultikits/zero/platform/folia/FoliaPlatform.class",
                            "com/ultikits/zero/platform/folia/runtime/internal/FoliaRuntimeBackend.class",
                            "com/ultikits/zero/platform/paper/PaperPlatform.class");
            assertThat(entries)
                    .as("the artifact must not shade another platform")
                    .noneMatch(name -> name.startsWith("com/ultikits/zero/platform/universal/"));
            assertThat(entries)
                    .as("the Folia artifact must reuse the Paper adapters")
                    .contains("com/ultikits/zero/platform/paper/ui/internal/PaperDialogs.class");
            Manifest manifest = archive.getManifest();
            assertThat(manifest).isNotNull();
            assertThat(manifest.getMainAttributes().getValue("Implementation-Title"))
                    .isEqualTo("UltiKits-Zero-Folia");
            assertThat(manifest.getMainAttributes().getValue("Implementation-Version"))
                    .isEqualTo(System.getProperty("zero.project.version"));
        }
    }

    private static String text(Element parent, String name) {
        NodeList nodes = parent.getElementsByTagName(name);
        if (nodes.getLength() == 0) {
            return "";
        }
        Node node = nodes.item(0);
        return node.getTextContent().trim();
    }
}
