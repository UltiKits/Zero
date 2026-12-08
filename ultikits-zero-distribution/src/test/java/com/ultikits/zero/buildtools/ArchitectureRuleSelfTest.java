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
                            com.ultikits.zero.game.fixtures.GameFixture.class,
                            com.ultikits.zero.game.fixtures.GameBukkitAccessFixture.class,
                            com.ultikits.zero.game.fixtures.GameInternalLeakFixture.class,
                            com.ultikits.zero.kernel.runtime.internal.FixtureInternal.class,
                            com.ultikits.zero.kernel.runtime.FixtureCycleA.class,
                            com.ultikits.zero.game.command.FixtureCycleB.class,
                            com.ultikits.zero.manager.ManagerFixture.class,
                            com.ultikits.zero.RootFixture.class,
                            com.ultikits.zero.platform.data.json.PlatformDataBukkitFixture.class);

    @Test
    void layerRuleDetectsTheKernelToGameBackEdge() {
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
    void platformDataRuleDetectsBukkitUse() {
        expectViolation(
                () -> ArchitectureRules.platformDataHasNoPaperDependencies().check(FIXTURES));
    }

    @Test
    void bukkitRuleDetectsAGameAccess() {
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
