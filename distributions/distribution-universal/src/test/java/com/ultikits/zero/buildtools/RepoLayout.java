package com.ultikits.zero.buildtools;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/** Resolves repository paths for build-time checks. */
public final class RepoLayout {

    public static final String ROOT_PROPERTY = "zero.repo.root";

    /** Leaf modules that own a POM, sources and tests. The distributions aggregator is separate. */
    public static final List<String> MODULE_DIRS =
            List.of(
                    "kernel",
                    "api",
                    "data",
                    "bukkit",
                    "paper",
                    "folia",
                    "bootstrap",
                    "distributions/distribution-universal",
                    "distributions/distribution-paper",
                    "distributions/distribution-folia");

    public static final String DISTRIBUTIONS_DIR = "distributions";
    public static final String UNIVERSAL_DISTRIBUTION = "distribution-universal";

    private RepoLayout() {}

    public static Path root() {
        String configured = System.getProperty(ROOT_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return requireRoot(Path.of(configured).toAbsolutePath().normalize());
        }
        Path current = Path.of("").toAbsolutePath().normalize();
        while (current != null) {
            if (Files.isRegularFile(current.resolve("pom.xml"))
                    && Files.isDirectory(current.resolve("kernel"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException(
                "Cannot locate the UltiKits Zero repository root. Set -D" + ROOT_PROPERTY + ".");
    }

    public static Path moduleDir(String module) {
        return root().resolve(module);
    }

    public static Path modulePom(String module) {
        return moduleDir(module).resolve("pom.xml");
    }

    public static List<Path> modulePoms() {
        return MODULE_DIRS.stream().map(RepoLayout::modulePom).toList();
    }

    public static Path mainJavaDir(String module) {
        return moduleDir(module).resolve("src/main/java");
    }

    public static List<Path> mainJavaDirs() {
        return MODULE_DIRS.stream()
                .map(RepoLayout::mainJavaDir)
                .filter(Files::isDirectory)
                .toList();
    }

    public static Path distributionsPom() {
        return root().resolve(DISTRIBUTIONS_DIR).resolve("pom.xml");
    }

    public static Path distributionDir(String name) {
        return root().resolve(DISTRIBUTIONS_DIR).resolve(name);
    }

    public static Path docsDir() {
        return root().resolve("docs");
    }

    public static Path distributionTarget() {
        return distributionDir(UNIVERSAL_DISTRIBUTION).resolve("target");
    }

    public static Path distributionJar() {
        String configured = System.getProperty("zero.distribution.jar");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured).toAbsolutePath().normalize();
        }
        return distributionTarget().resolve("UltiKits-Zero-" + projectVersion() + ".jar");
    }

    public static Path flattenedPom() {
        String configured = System.getProperty("zero.flattened.pom");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured).toAbsolutePath().normalize();
        }
        return distributionDir(UNIVERSAL_DISTRIBUTION).resolve(".flattened-pom.xml");
    }

    public static String projectVersion() {
        String configured = System.getProperty("zero.project.version");
        return configured == null || configured.isBlank() ? "0.5.0" : configured;
    }

    private static Path requireRoot(Path candidate) {
        if (!Files.isRegularFile(candidate.resolve("pom.xml"))
                || !Files.isDirectory(candidate.resolve("kernel"))) {
            throw new IllegalStateException(
                    "Configured repository root is not an UltiKits Zero checkout: " + candidate);
        }
        return candidate;
    }

    public static String relative(Path path) {
        Path root = root();
        Path absolute = Objects.requireNonNull(path, "path").toAbsolutePath().normalize();
        return absolute.startsWith(root)
                ? root.relativize(absolute).toString().replace('\\', '/')
                : absolute.toString().replace('\\', '/');
    }
}
