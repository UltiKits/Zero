package com.ultikits.zero.kernel.runtime.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ComponentScannerTest {

    private final ComponentScanner scanner = new ComponentScanner();

    @Test
    void keepsOnlyValidComponentsAndReportsTheRest() {
        Diagnostics diagnostics = new Diagnostics();
        List<Class<?>> components =
                scanner.loadComponents(
                        List.of(
                                ScannerComponentFixture.class.getName(),
                                AbstractScannerComponentFixture.class.getName(),
                                PlainScannerFixture.class.getName(),
                                NestedComponent.class.getName(),
                                "com.example.missing.NotThere"),
                        getClass().getClassLoader(),
                        diagnostics);

        assertThat(components).containsExactly(ScannerComponentFixture.class);
        assertThat(diagnostics.all()).hasSize(3);
        assertThat(diagnostics.all())
                .allMatch(diagnostic -> diagnostic.code() == ErrorCode.CONTAINER_INVALID_COMPONENT);
    }

    @Test
    void listsTopLevelClassNamesInThePluginJar(@TempDir Path tempDirectory) throws IOException {
        Path jar = tempDirectory.resolve("plugin.jar");
        try (OutputStream output = Files.newOutputStream(jar);
                JarOutputStream archive = new JarOutputStream(output)) {
            addEntry(archive, "com/example/Plugin.class");
            addEntry(archive, "com/example/Inner$Nested.class");
            addEntry(archive, "com/example/package-info.class");
            addEntry(archive, "module-info.class");
            addEntry(archive, "META-INF/MANIFEST.MF");
            addEntry(archive, "META-INF/versions/1/com/example/Plugin.class");
            addEntry(archive, "com/example/sub/Other.class");
        }

        assertThat(scanner.classNamesInJar(jar, List.of("com.example")))
                .containsExactly("com.example.Plugin", "com.example.sub.Other");
    }

    private static void addEntry(JarOutputStream archive, String name) throws IOException {
        archive.putNextEntry(new JarEntry(name));
        archive.closeEntry();
    }

    @Component
    static final class NestedComponent {}
}
