package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Proves that every text rule fires on a fixture that violates it. */
class SourceRulesSelfTest {

    private static final int MAX_LINES = 5;

    private static final Set<String> EXPECTED_RULES =
            Set.of(
                    SourceRules.MISSING_PACKAGE,
                    SourceRules.PACKAGE_OUTSIDE_NAMESPACE,
                    SourceRules.BANNED_PACKAGE,
                    SourceRules.FILE_TOO_LONG,
                    SourceRules.STATIC_MUTABLE_FIELD,
                    SourceRules.PACKAGE_NAME_LITERAL,
                    SourceRules.RELATIVE_RESOURCE,
                    SourceRules.SERVICE_LOADER,
                    SourceRules.THREAD_LOCAL,
                    SourceRules.SYSTEM_OUT_ERR,
                    SourceRules.PRINT_STACK_TRACE,
                    SourceRules.THREAD_CREATION,
                    SourceRules.SET_ACCESSIBLE,
                    SourceRules.PROCESS_OR_NETWORK,
                    SourceRules.BUKKIT_STATIC_OUTSIDE_PLATFORM);

    @Test
    void everyRuleFiresOnItsFixture() {
        Path fixtures =
                RepoLayout.moduleDir("distributions/distribution-universal")
                        .resolve("src/test/resources/fixtures/violations");
        SourceRules.Scan scan = SourceRules.fixtureTree(fixtures, MAX_LINES).scan();
        assertThat(scan.files()).isNotEmpty();
        Set<String> rules =
                scan.violations().stream().map(Violation::rule).collect(Collectors.toSet());
        assertThat(rules)
                .as(
                        "rules that fired: %s%nviolations: %s",
                        rules, String.join("\n", scan.messages()))
                .containsAll(EXPECTED_RULES);
    }
}
