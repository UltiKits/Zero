package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

/** POM-level policy: scopes, allowlists, back-edge bans and the three deployable modules. */
class DependencyPolicyTest {

    private static final String KERNEL = "kernel";
    private static final String API = "api";
    private static final String DATA = "data";
    private static final String BUKKIT = "bukkit";
    private static final String PAPER = "paper";
    private static final String FOLIA = "folia";
    private static final String BOOTSTRAP = "bootstrap";
    private static final String UNIVERSAL = "distribution/universal";
    private static final String PAPER_DISTRIBUTION = "distribution/paper";
    private static final String FOLIA_DISTRIBUTION = "distribution/folia";

    private static final List<String> LEAF_MODULES =
            List.of(
                    KERNEL,
                    API,
                    DATA,
                    BUKKIT,
                    PAPER,
                    FOLIA,
                    BOOTSTRAP,
                    UNIVERSAL,
                    PAPER_DISTRIBUTION,
                    FOLIA_DISTRIBUTION);

    private static final Set<String> KERNEL_DEPENDENCIES =
            Set.of(
                    "net.kyori:adventure-api:provided",
                    "net.kyori:adventure-key:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test");

    private static final Set<String> API_DEPENDENCIES =
            Set.of(
                    "com.ultikits:kernel:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test");

    private static final Set<String> DATA_DEPENDENCIES =
            Set.of(
                    "com.ultikits:kernel:compile",
                    "com.ultikits:api:compile",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test");

    private static final Set<String> BUKKIT_DEPENDENCIES =
            Set.of(
                    "com.ultikits:kernel:compile",
                    "com.ultikits:api:compile",
                    "com.ultikits:data:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test");

    private static final Set<String> PAPER_DEPENDENCIES =
            Set.of(
                    "com.ultikits:kernel:compile",
                    "com.ultikits:api:compile",
                    "com.ultikits:data:compile",
                    "com.ultikits:bukkit:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test");

    private static final Set<String> FOLIA_DEPENDENCIES =
            Set.of(
                    "com.ultikits:kernel:compile",
                    "com.ultikits:api:compile",
                    "com.ultikits:data:compile",
                    "com.ultikits:bukkit:compile",
                    "com.ultikits:paper:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test");

    private static final Set<String> BOOTSTRAP_DEPENDENCIES =
            Set.of(
                    "com.ultikits:kernel:compile",
                    "com.ultikits:api:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test",
                    "com.ultikits:paper:test");

    private static final Set<String> UNIVERSAL_DEPENDENCIES =
            Set.of(
                    "com.ultikits:bootstrap:compile",
                    "com.ultikits:paper:compile",
                    "com.ultikits:folia:compile",
                    "com.ultikits:data:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test",
                    "com.tngtech.archunit:archunit:test",
                    "org.mockbukkit.mockbukkit:mockbukkit-v26.3:test");

    private static final Set<String> PAPER_DISTRIBUTION_DEPENDENCIES =
            Set.of(
                    "com.ultikits:bootstrap:compile",
                    "com.ultikits:paper:compile",
                    "com.ultikits:data:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test");

    private static final Set<String> FOLIA_DISTRIBUTION_DEPENDENCIES =
            Set.of(
                    "com.ultikits:bootstrap:compile",
                    "com.ultikits:folia:compile",
                    "com.ultikits:data:compile",
                    "io.papermc.paper:paper-api:provided",
                    "org.jetbrains:annotations:provided",
                    "org.junit.jupiter:junit-jupiter:test",
                    "org.assertj:assertj-core:test");

    @Test
    void moduleCoordinatesAreStable() {
        Document root = rootPom();
        assertThat(Poms.text(Poms.project(root), "artifactId")).isEqualTo("UltiKits-Zero-Parent");
        assertThat(Poms.text(Poms.project(root), "packaging")).isEqualTo("pom");
        assertThat(Poms.modules(root))
                .containsExactly(
                        KERNEL, API, DATA, BUKKIT, PAPER, FOLIA, BOOTSTRAP, "distribution");

        assertThat(Poms.modules(Poms.parse(RepoLayout.distributionPom())))
                .containsExactly("paper", "folia", "universal");
        assertThat(Poms.text(Poms.project(Poms.parse(RepoLayout.distributionPom())), "artifactId"))
                .isEqualTo("distribution");

        assertThat(artifactId(KERNEL)).isEqualTo("kernel");
        assertThat(artifactId(API)).isEqualTo("api");
        assertThat(artifactId(DATA)).isEqualTo("data");
        assertThat(artifactId(BUKKIT)).isEqualTo("bukkit");
        assertThat(artifactId(PAPER)).isEqualTo("paper");
        assertThat(artifactId(FOLIA)).isEqualTo("folia");
        assertThat(artifactId(BOOTSTRAP)).isEqualTo("bootstrap");
        assertThat(artifactId(UNIVERSAL)).isEqualTo("UltiKits-Zero");
        assertThat(artifactId(PAPER_DISTRIBUTION)).isEqualTo("UltiKits-Zero-Paper");
        assertThat(artifactId(FOLIA_DISTRIBUTION)).isEqualTo("UltiKits-Zero-Folia");
    }

    @Test
    void rootHasNoDeclaredDependencies() {
        assertThat(Poms.directDependencies(rootPom())).isEmpty();
        assertThat(Poms.directDependencies(Poms.parse(RepoLayout.distributionPom()))).isEmpty();
    }

    @Test
    void kernelHasNoPaperDependency() {
        assertThat(dependencySet(KERNEL)).noneMatch(entry -> entry.startsWith("io.papermc.paper:"));
        assertThat(dependencySet(KERNEL)).noneMatch(entry -> entry.startsWith("org.bukkit:"));
    }

    @Test
    void dataHasNoPaperDependency() {
        assertThat(dependencySet(DATA)).noneMatch(entry -> entry.startsWith("io.papermc.paper:"));
        assertThat(dependencySet(DATA)).noneMatch(entry -> entry.startsWith("org.bukkit:"));
    }

    @Test
    void bootstrapHasNoImplementationDependencies() {
        assertThat(
                        dependencies(BOOTSTRAP).stream()
                                .filter(dependency -> dependency.scope().equals("compile"))
                                .map(Poms.Dependency::coordinate)
                                .toList())
                .containsExactlyInAnyOrder("com.ultikits:kernel", "com.ultikits:api");
    }

    @Test
    void paperIsProvidedWhereverItAppears() {
        for (String module :
                List.of(
                        API,
                        BUKKIT,
                        PAPER,
                        FOLIA,
                        BOOTSTRAP,
                        UNIVERSAL,
                        PAPER_DISTRIBUTION,
                        FOLIA_DISTRIBUTION)) {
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
        assertThat(internalCompileDependencies(KERNEL)).isEmpty();
        assertThat(internalCompileDependencies(API)).containsExactly("com.ultikits:kernel");
        assertThat(internalCompileDependencies(DATA))
                .containsExactlyInAnyOrder("com.ultikits:kernel", "com.ultikits:api");
        assertThat(internalCompileDependencies(BUKKIT))
                .containsExactlyInAnyOrder(
                        "com.ultikits:kernel", "com.ultikits:api", "com.ultikits:data");
        assertThat(internalCompileDependencies(PAPER))
                .containsExactlyInAnyOrder(
                        "com.ultikits:kernel",
                        "com.ultikits:api",
                        "com.ultikits:data",
                        "com.ultikits:bukkit");
        assertThat(internalCompileDependencies(FOLIA))
                .containsExactlyInAnyOrder(
                        "com.ultikits:kernel",
                        "com.ultikits:api",
                        "com.ultikits:data",
                        "com.ultikits:bukkit",
                        "com.ultikits:paper");
        assertThat(internalCompileDependencies(BOOTSTRAP))
                .containsExactlyInAnyOrder("com.ultikits:kernel", "com.ultikits:api");
        assertThat(internalCompileDependencies(UNIVERSAL))
                .containsExactlyInAnyOrder(
                        "com.ultikits:bootstrap",
                        "com.ultikits:paper",
                        "com.ultikits:folia",
                        "com.ultikits:data");
        assertThat(internalCompileDependencies(PAPER_DISTRIBUTION))
                .containsExactlyInAnyOrder(
                        "com.ultikits:bootstrap", "com.ultikits:paper", "com.ultikits:data");
        assertThat(internalCompileDependencies(FOLIA_DISTRIBUTION))
                .containsExactlyInAnyOrder(
                        "com.ultikits:bootstrap", "com.ultikits:folia", "com.ultikits:data");
    }

    @Test
    void dependencyAllowlistsAreExact() {
        assertThat(dependencySet(KERNEL)).containsExactlyInAnyOrderElementsOf(KERNEL_DEPENDENCIES);
        assertThat(dependencySet(API)).containsExactlyInAnyOrderElementsOf(API_DEPENDENCIES);
        assertThat(dependencySet(DATA)).containsExactlyInAnyOrderElementsOf(DATA_DEPENDENCIES);
        assertThat(dependencySet(BUKKIT)).containsExactlyInAnyOrderElementsOf(BUKKIT_DEPENDENCIES);
        assertThat(dependencySet(PAPER)).containsExactlyInAnyOrderElementsOf(PAPER_DEPENDENCIES);
        assertThat(dependencySet(FOLIA)).containsExactlyInAnyOrderElementsOf(FOLIA_DEPENDENCIES);
        assertThat(dependencySet(BOOTSTRAP))
                .containsExactlyInAnyOrderElementsOf(BOOTSTRAP_DEPENDENCIES);
        assertThat(dependencySet(UNIVERSAL))
                .containsExactlyInAnyOrderElementsOf(UNIVERSAL_DEPENDENCIES);
        assertThat(dependencySet(PAPER_DISTRIBUTION))
                .containsExactlyInAnyOrderElementsOf(PAPER_DISTRIBUTION_DEPENDENCIES);
        assertThat(dependencySet(FOLIA_DISTRIBUTION))
                .containsExactlyInAnyOrderElementsOf(FOLIA_DISTRIBUTION_DEPENDENCIES);
    }

    @Test
    void dependencyVersionsArePinnedOrManaged() {
        for (String module : LEAF_MODULES) {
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
    void deploySkipIsOnlyOverriddenByTheDistributions() {
        assertThat(Poms.property(rootPom(), "maven.deploy.skip")).isEqualTo("true");
        assertThat(Poms.property(Poms.parse(RepoLayout.distributionPom()), "maven.deploy.skip"))
                .isEmpty();
        for (String module : List.of(KERNEL, API, DATA, BUKKIT, PAPER, FOLIA, BOOTSTRAP)) {
            assertThat(Poms.property(modulePom(module), "maven.deploy.skip"))
                    .as("%s must inherit deploy.skip=true", module)
                    .isEmpty();
        }
        assertThat(Poms.property(modulePom(UNIVERSAL), "maven.deploy.skip")).isEqualTo("false");
        assertThat(Poms.property(modulePom(PAPER_DISTRIBUTION), "maven.deploy.skip"))
                .isEqualTo("false");
        assertThat(Poms.property(modulePom(FOLIA_DISTRIBUTION), "maven.deploy.skip"))
                .isEqualTo("false");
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

    private static Set<String> internalCompileDependencies(String module) {
        return dependencies(module).stream()
                .filter(dependency -> dependency.groupId().equals("com.ultikits"))
                .filter(dependency -> dependency.scope().equals("compile"))
                .map(Poms.Dependency::coordinate)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Set<String> dependencySet(String module) {
        return dependencies(module).stream()
                .map(dependency -> dependency.coordinate() + ":" + dependency.scope())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
