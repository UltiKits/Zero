package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.Test;

/**
 * Verifies that the published JAR contains no relocated or accidentally shaded dependency packages.
 * The library is deliberately dependency-free, so any third-party class is a release blocker.
 */
class RelocationIT {

    private static final List<String> FORBIDDEN_PREFIXES =
            List.of(
                    "org/yaml/",
                    "net/kyori/",
                    "org/bukkit/",
                    "io/papermc/",
                    "com/google/",
                    "org/slf4j/",
                    "org/junit/",
                    "org/assertj/",
                    "org/mockbukkit/",
                    "net/bytebuddy/");

    @Test
    void shadedJarHasNoThirdPartyClasses() throws IOException {
        Path jar = RepoLayout.distributionJar();
        assertThat(jar).isRegularFile();
        try (JarFile archive = new JarFile(jar.toFile())) {
            List<String> classes =
                    archive.stream()
                            .map(ZipEntry::getName)
                            .filter(name -> name.endsWith(".class"))
                            .toList();
            assertThat(classes).isNotEmpty();
            for (String entry : classes) {
                assertThat(entry)
                        .as("third-party class leaked into the shaded JAR")
                        .startsWith("com/ultikits/zero/");
                for (String prefix : FORBIDDEN_PREFIXES) {
                    assertThat(entry).doesNotStartWith(prefix);
                }
            }
            assertThat(archive.stream().map(ZipEntry::getName))
                    .noneMatch(name -> name.startsWith("META-INF/versions/"));
        }
    }
}
