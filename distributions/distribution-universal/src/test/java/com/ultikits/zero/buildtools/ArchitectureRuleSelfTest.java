package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

/** Proves that every production architecture rule detects its corresponding violation. */
class ArchitectureRuleSelfTest {

    private static final JavaClasses FIXTURES =
            new ClassFileImporter()
                    .importClasses(
                            com.ultikits.zero.kernel.fixtures.KernelBukkitFixture.class,
                            com.ultikits.zero.kernel.fixtures.KernelGameFixture.class,
                            com.ultikits.zero.api.fixtures.ApiFixture.class,
                            com.ultikits.zero.api.fixtures.ApiBukkitAccessFixture.class,
                            com.ultikits.zero.api.fixtures.ApiInternalLeakFixture.class,
                            com.ultikits.zero.bootstrap.fixtures.BootstrapPlatformFixture.class,
                            com.ultikits.zero.kernel.runtime.internal.FixtureInternal.class,
                            com.ultikits.zero.kernel.runtime.FixtureCycleA.class,
                            com.ultikits.zero.api.command.FixtureCycleB.class,
                            com.ultikits.zero.manager.ManagerFixture.class,
                            com.ultikits.zero.RootFixture.class,
                            com.ultikits.zero.data.fixtures.DataBukkitFixture.class);

    @Test
    void layerRuleDetectsTheKernelToApiBackEdge() {
        expectViolation(() -> ArchitectureRules.layers().allowEmptyShould(true).check(FIXTURES));
    }

    @Test
    void sliceRuleDetectsTheRuntimeCommandCycle() {
        expectViolation(() -> ArchitectureRules.slicesAreFreeOfCycles().check(FIXTURES));
    }

    @Test
    void kernelRuleDetectsBukkitUse() {
        expectViolation(() -> ArchitectureRules.kernelHasNoPlatformDependencies().check(FIXTURES));
    }

    @Test
    void dataRuleDetectsBukkitUse() {
        expectViolation(() -> ArchitectureRules.dataHasNoPaperDependencies().check(FIXTURES));
    }

    @Test
    void bootstrapRuleDetectsAnImplementationImport() {
        expectViolation(
                () -> ArchitectureRules.bootstrapHasNoImplementationDependencies().check(FIXTURES));
    }

    @Test
    void bukkitRuleDetectsAnApiAccess() {
        expectViolation(
                () ->
                        ArchitectureRules.bukkitEntryPointIsOnlyUsedInPlatformOrBootstrap()
                                .check(FIXTURES));
    }

    @Test
    void packageRuleDetectsTheManagerPackage() {
        expectViolation(() -> ArchitectureRules.bannedPackageNames().check(FIXTURES));
    }

    @Test
    void rootPackageRuleDetectsAnUnexpectedEntryType() {
        expectViolation(
                () -> ArchitectureRules.rootPackageContainsOnlyEntryTypes().check(FIXTURES));
    }

    @Test
    void internalRuleDetectsACrossSliceLeak() {
        expectViolation(
                () -> {
                    for (ArchRule rule :
                            ArchitectureRules.internalPackagesDoNotLeakAcrossSlices()) {
                        rule.check(FIXTURES);
                    }
                });
    }

    private static void expectViolation(ThrowingCallable callable) {
        assertThatThrownBy(callable).isInstanceOf(AssertionError.class);
    }
}
