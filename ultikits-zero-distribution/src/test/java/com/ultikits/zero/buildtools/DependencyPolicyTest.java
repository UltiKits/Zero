package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

/** POM-level policy: scopes, allowlists, back-edge bans and the single deployable module. */
class DependencyPolicyTest {

    private static final String KERNEL = "ultikits-zero-kernel";
    private static final String GAME = "ultikits-zero-game";
    private static final String PLATFORM = "ultikits-zero-platform";
    private static final String DISTRIBUTION = "ultikits-zero-distribution";

    private static final Set<String> KERNEL_DEPENDENCIES =
            Set.of(
                    "net.kyori:adventure-api:provided",
                    "net.kyori:adventure-key:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test");

    private static final Set<String> GAME_DEPENDENCIES =
            Set.of(
                    "com.ultikits:ultikits-zero-kernel:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test");

    private static final Set<String> PLATFORM_DEPENDENCIES =
            Set.of(
                    "com.ultikits:ultikits-zero-game:compile",
                    "com.ultikits:ultikits-zero-kernel:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test");

    private static final Set<String> DISTRIBUTION_DEPENDENCIES =
            Set.of(
                    "com.ultikits:ultikits-zero-kernel:compile",
                    "com.ultikits:ultikits-zero-game:compile",
                    "com.ultikits:ultikits-zero-platform:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "com.tngtech.archunit:archunit:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test");

    @Test
    void moduleCoordinatesAreStable() {
        Document root = rootPom();
        assertThat(Poms.text(Poms.project(root), "artifactId")).isEqualTo("UltiKits-Zero-Parent");
        assertThat(Poms.text(Poms.project(root), "packaging")).isEqualTo("pom");
        assertThat(Poms.modules(root)).containsExactly(KERNEL, GAME, PLATFORM, DISTRIBUTION);

        assertThat(artifactId(KERNEL)).isEqualTo("ultikits-zero-kernel");
        assertThat(artifactId(GAME)).isEqualTo("ultikits-zero-game");
        assertThat(artifactId(PLATFORM)).isEqualTo("ultikits-zero-platform");
        assertThat(artifactId(DISTRIBUTION)).isEqualTo("UltiKits-Zero");
    }

    @Test
    void rootHasNoDeclaredDependencies() {
        assertThat(Poms.directDependencies(rootPom())).isEmpty();
    }

    @Test
    void kernelHasNoPaperDependency() {
        assertThat(dependencySet(KERNEL)).noneMatch(entry -> entry.startsWith("io.papermc.paper:"));
        assertThat(dependencySet(KERNEL)).noneMatch(entry -> entry.startsWith("org.bukkit:"));
    }

    @Test
    void paperIsProvidedWhereverItAppears() {
        for (String module : List.of(GAME, PLATFORM, DISTRIBUTION)) {
            assertThat(dependencySet(module))
                    .as("%s must declare paper-api as provided", module)
                    .contains("io.papermc.paper:paper-api:provided");
        }
    }

    @Test
    void adventureIsProvidedInKernel() {
        assertThat(dependencySet(KERNEL))
                .contains("net.kyori:adventure-api:provided", "net.kyori:adventure-key:provided");
    }

    @Test
    void layerBackEdgesAreAbsent() {
        assertThat(dependencySet(KERNEL))
                .noneMatch(entry -> entry.startsWith("com.ultikits:ultikits-zero-game:"))
                .noneMatch(entry -> entry.startsWith("com.ultikits:ultikits-zero-platform:"))
                .noneMatch(entry -> entry.startsWith("com.ultikits:UltiKits-Zero:"));
        assertThat(dependencySet(GAME))
                .noneMatch(entry -> entry.startsWith("com.ultikits:ultikits-zero-platform:"))
                .noneMatch(entry -> entry.startsWith("com.ultikits:UltiKits-Zero:"));
        assertThat(dependencySet(PLATFORM))
                .noneMatch(entry -> entry.startsWith("com.ultikits:UltiKits-Zero:"));
    }

    @Test
    void dependencyAllowlistsAreExact() {
        assertThat(dependencySet(KERNEL)).containsExactlyInAnyOrderElementsOf(KERNEL_DEPENDENCIES);
        assertThat(dependencySet(GAME)).containsExactlyInAnyOrderElementsOf(GAME_DEPENDENCIES);
        assertThat(dependencySet(PLATFORM))
                .containsExactlyInAnyOrderElementsOf(PLATFORM_DEPENDENCIES);
        assertThat(dependencySet(DISTRIBUTION))
                .containsExactlyInAnyOrderElementsOf(DISTRIBUTION_DEPENDENCIES);
    }

    @Test
    void dependencyVersionsArePinnedOrManaged() {
        for (String module : List.of(KERNEL, GAME, PLATFORM, DISTRIBUTION)) {
            for (Poms.Dependency dependency : dependencies(module)) {
                assertThat(dependency.version())
                        .as(
                                "%s declares an unstable version for %s",
                                module, dependency.coordinate())
                        .doesNotContain("[", "(", ")", "LATEST", "RELEASE", "+");
                if (dependency.groupId().equals("com.ultikits")) {
                    assertThat(dependency.version())
                            .as(
                                    "internal dependency %s must follow the reactor version",
                                    dependency.coordinate())
                            .isEqualTo("${project.version}");
                }
            }
        }
    }

    @Test
    void deploySkipIsOnlyOverriddenByTheDistribution() {
        assertThat(Poms.property(rootPom(), "maven.deploy.skip")).isEqualTo("true");
        assertThat(Poms.property(modulePom(KERNEL), "maven.deploy.skip")).isEmpty();
        assertThat(Poms.property(modulePom(GAME), "maven.deploy.skip")).isEmpty();
        assertThat(Poms.property(modulePom(PLATFORM), "maven.deploy.skip")).isEmpty();
        assertThat(Poms.property(modulePom(DISTRIBUTION), "maven.deploy.skip")).isEqualTo("false");
    }

    @Test
    void paperRepositoryIsDeclaredForTheBuild() {
        String repositories =
                Poms.firstChild(Poms.project(rootPom()), "repositories").getTextContent();
        assertThat(repositories).contains("https://repo.papermc.io/repository/maven-public/");
    }

    private static Document rootPom() {
        return Poms.parse(RepoLayout.root().resolve("pom.xml"));
    }

    private static Document modulePom(String module) {
        return Poms.parse(RepoLayout.modulePom(module));
    }

    private static String artifactId(String module) {
        return Poms.text(Poms.project(modulePom(module)), "artifactId");
    }

    private static List<Poms.Dependency> dependencies(String module) {
        return Poms.directDependencies(modulePom(module));
    }

    private static Set<String> dependencySet(String module) {
        return dependencies(module).stream()
                .map(dependency -> dependency.coordinate() + ":" + dependency.scope())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
