package com.ultikits.zero.buildtools;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.Architectures.LayeredArchitecture;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** The executable half of the layer and slice rules, shared by the gate and its self-test. */
public final class ArchitectureRules {

    public static final String ZERO = "com.ultikits.zero";

    /**
     * Composition packages allowed to instantiate lower-layer internals: the entry package and the
     * three platform entry packages. No other slice gets this exemption.
     */
    public static final List<String> COMPOSITION_PACKAGES =
            List.of(
                    ZERO,
                    ZERO + ".bootstrap..",
                    ZERO + ".platform.paper",
                    ZERO + ".platform.folia",
                    ZERO + ".platform.universal");

    private ArchitectureRules() {}

    public static LayeredArchitecture layers() {
        return layeredArchitecture()
                .consideringAllDependencies()
                .layer("kernel")
                .definedBy(ZERO + ".kernel..")
                .layer("api")
                .definedBy(ZERO + ".api..")
                .layer("platform")
                .definedBy(ZERO + ".data..", ZERO + ".bukkit..", ZERO + ".platform..")
                .layer("bootstrap")
                .definedBy(ZERO, ZERO + ".bootstrap..")
                .whereLayer("kernel")
                .mayOnlyBeAccessedByLayers("api", "platform", "bootstrap")
                .whereLayer("api")
                .mayOnlyBeAccessedByLayers("platform", "bootstrap")
                .whereLayer("platform")
                .mayOnlyBeAccessedByLayers("bootstrap")
                .whereLayer("bootstrap")
                .mayNotBeAccessedByAnyLayer();
    }

    public static ArchRule slicesAreFreeOfCycles() {
        return slices().assignedFrom(
                        new SliceAssignment() {
                            @Override
                            public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
                                String slice = Slices.ofPackage(javaClass.getPackageName());
                                return Slices.UNASSIGNED.equals(slice)
                                        ? SliceIdentifier.ignore()
                                        : SliceIdentifier.of(slice);
                            }

                            @Override
                            public String getDescription() {
                                return "layer.slice ownership slices";
                            }
                        })
                .should()
                .beFreeOfCycles()
                .allowEmptyShould(true);
    }

    public static ArchRule kernelHasNoPlatformDependencies() {
        return noClasses()
                .that()
                .resideInAPackage(ZERO + ".kernel..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.bukkit..", "io.papermc..", "com.mojang..", "net.minecraft..")
                .allowEmptyShould(true);
    }

    public static ArchRule dataHasNoPaperDependencies() {
        return noClasses()
                .that()
                .resideInAPackage(ZERO + ".data..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("org.bukkit..", "io.papermc..")
                .allowEmptyShould(true);
    }

    public static ArchRule bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap() {
        return noClasses()
                .that()
                .resideOutsideOfPackages(
                        ZERO + ".platform..", ZERO + ".bukkit..", ZERO + ".bootstrap..")
                .should()
                .dependOnClassesThat()
                .haveFullyQualifiedName("org.bukkit.Bukkit")
                .allowEmptyShould(true);
    }

    /**
     * The composition root depends on the kernel and api abstractions only. The platform
     * implementations are injected through {@code Platform}, never imported here.
     */
    public static ArchRule bootstrapHasNoImplementationDependencies() {
        return noClasses()
                .that()
                .resideInAnyPackage(ZERO, ZERO + ".bootstrap..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(ZERO + ".data..", ZERO + ".bukkit..", ZERO + ".platform..")
                .allowEmptyShould(true);
    }

    public static ArchRule bannedPackageNames() {
        return noClasses()
                .should()
                .resideInAnyPackage(
                        "..utils..",
                        "..util..",
                        "..impl..",
                        "..common..",
                        "..shared..",
                        "..manager..",
                        "..abstracts..",
                        "..interfaces..",
                        "..helper..")
                .allowEmptyShould(true);
    }

    public static ArchRule rootPackageContainsOnlyEntryTypes() {
        return classes()
                .that()
                .resideInAPackage(ZERO)
                .should()
                .haveNameMatching(ZERO.replace(".", "\\.") + "\\.(Zero|ZeroBuilder|ZeroPlugin)")
                .allowEmptyShould(true);
    }

    /**
     * A slice may use its own {@code internal} packages from any layer, but no other slice may. The
     * composition packages are exempt (ADR-0006 and ADR-0014): they must construct kernel, data,
     * Bukkit and platform mechanisms, and exposing those as public bridge types would inflate the
     * API.
     */
    public static List<ArchRule> internalPackagesDoNotLeakAcrossSlices() {
        return Slices.OWNED.stream()
                .<ArchRule>map(
                        slice -> {
                            List<String> packages = new ArrayList<>(COMPOSITION_PACKAGES);
                            packages.add(ZERO + ".." + slice + "..");
                            return noClasses()
                                    .that()
                                    .resideOutsideOfPackages(packages.toArray(String[]::new))
                                    .should()
                                    .dependOnClassesThat()
                                    .resideInAPackage(ZERO + ".." + slice + ".internal..")
                                    .allowEmptyShould(true);
                        })
                .toList();
    }

    public static List<ArchRule> all() {
        return Stream.of(
                        slicesAreFreeOfCycles(),
                        kernelHasNoPlatformDependencies(),
                        dataHasNoPaperDependencies(),
                        bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap(),
                        bootstrapHasNoImplementationDependencies(),
                        bannedPackageNames(),
                        rootPackageContainsOnlyEntryTypes())
                .toList();
    }
}
