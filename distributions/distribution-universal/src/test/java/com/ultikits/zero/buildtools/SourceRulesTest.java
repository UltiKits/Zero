package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Text-level rules over every main source root of the reactor. */
class SourceRulesTest {

    @Test
    void productionSourcesObeyTheSourceRules() {
        SourceRules.Scan scan = SourceRules.repository().scan();
        assertThat(scan.files().size()).isGreaterThanOrEqualTo(28);
        assertThat(scan.violations())
                .as(
                        "source rule violations:%n%s",
                        String.join(System.lineSeparator(), scan.messages()))
                .isEmpty();
    }
}
