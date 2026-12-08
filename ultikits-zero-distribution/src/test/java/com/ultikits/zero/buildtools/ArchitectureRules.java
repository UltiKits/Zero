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
import java.util.List;

/** The executable half of the layer and slice rules, shared by the gate and its self-test. */
public final class ArchitectureRules {

    public static final String ZERO = "com.ultikits.zero";

    private ArchitectureRules() {}

    public static LayeredArchitecture layers() {
        return layeredArchitecture()
                .consideringAllDependencies()
                .layer("kernel")
                .definedBy(ZERO + ".kernel..")
                .layer("game")
                .definedBy(ZERO + ".game..")
                .layer("platform")
                .definedBy(ZERO + ".platform..")
                .layer("bootstrap")
                .definedBy(ZERO, ZERO + ".bootstrap..")
                .whereLayer("kernel")
                .mayOnlyBeAccessedByLayers("game", "platform", "bootstrap")
                .whereLayer("game")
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

    public static ArchRule platformDataHasNoPaperDependencies() {
        return noClasses()
                .that()
                .resideInAPackage(ZERO + ".platform.data..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("org.bukkit..", "io.papermc..")
                .allowEmptyShould(true);
    }

    public static ArchRule bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap() {
        return noClasses()
                .that()
                .resideOutsideOfPackages(ZERO + ".platform..", ZERO + ".bootstrap..")
                .should()
                .dependOnClassesThat()
                .haveFullyQualifiedName("org.bukkit.Bukkit")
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
     * composition root is exempt (ADR-0006): {@code bootstrap} must construct kernel and platform
     * mechanisms, and exposing them as public bridge types would inflate the API.
     */
    public static List<ArchRule> internalPackagesDoNotLeakAcrossSlices() {
        return Slices.OWNED.stream()
                .<ArchRule>map(
                        slice ->
                                noClasses()
                                        .that()
                                        .resideOutsideOfPackages(
                                                ZERO + ".." + slice + "..", ZERO + ".bootstrap..")
                                        .should()
                                        .dependOnClassesThat()
                                        .resideInAPackage(ZERO + ".." + slice + ".internal..")
                                        .allowEmptyShould(true))
                .toList();
    }

    public static List<ArchRule> all() {
        return List.of(
                slicesAreFreeOfCycles(),
                kernelHasNoPlatformDependencies(),
                platformDataHasNoPaperDependencies(),
                bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap(),
                bannedPackageNames(),
                rootPackageContainsOnlyEntryTypes());
    }
}
