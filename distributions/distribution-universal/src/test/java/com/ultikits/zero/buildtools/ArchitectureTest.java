package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

/**
 * Executable layer and slice rules over the production classes of the reactor.
 *
 * <p>Empty rules are allowed while the M0 skeleton has no types; {@code ArchitectureRuleSelfTest}
 * proves each rule still detects a violation, so this gate cannot silently become a no-op.
 */
class ArchitectureTest {

    private static final JavaClasses PRODUCTION =
            new ClassFileImporter()
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_PACKAGE_INFOS)
                    .importPackages("com.ultikits.zero");

    @Test
    void layersRespectDependencyDirection() {
        ArchitectureRules.layers().allowEmptyShould(true).check(PRODUCTION);
    }

    @Test
    void slicesAreFreeOfCycles() {
        ArchitectureRules.slicesAreFreeOfCycles().check(PRODUCTION);
    }

    @Test
    void kernelIsPlatformFree() {
        ArchitectureRules.kernelHasNoPlatformDependencies().check(PRODUCTION);
    }

    @Test
    void dataIsPaperFree() {
        ArchitectureRules.dataHasNoPaperDependencies().check(PRODUCTION);
    }

    @Test
    void bootstrapDependsOnlyOnAbstractions() {
        ArchitectureRules.bootstrapHasNoImplementationDependencies().check(PRODUCTION);
    }

    @Test
    void bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap() {
        ArchitectureRules.bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap().check(PRODUCTION);
    }

    @Test
    void packageNamesFollowTheContract() {
        ArchitectureRules.bannedPackageNames().check(PRODUCTION);
    }

    @Test
    void rootPackageContainsOnlyEntryTypes() {
        ArchitectureRules.rootPackageContainsOnlyEntryTypes().check(PRODUCTION);
    }

    @Test
    void internalPackagesDoNotLeakAcrossSlices() {
        for (ArchRule rule : ArchitectureRules.internalPackagesDoNotLeakAcrossSlices()) {
            rule.check(PRODUCTION);
        }
    }

    @Test
    void productionClassesStayInsideTheZeroNamespace() {
        assertThat(PRODUCTION.stream())
                .allMatch(
                        javaClass -> javaClass.getPackageName().startsWith(ArchitectureRules.ZERO));
    }
}
