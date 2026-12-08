package com.ultikits.zero.game.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class TicksTest {

    @Test
    void convertsSecondsAndRejectsNegativeValues() {
        assertThat(Ticks.ofSeconds(1.5).value()).isEqualTo(30);
        assertThat(Ticks.zero().value()).isZero();
        assertThatThrownBy(() -> Ticks.of(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Ticks.ofSeconds(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void convertsDurationsBothWays() {
        assertThat(Ticks.of(Duration.ofMillis(50)).value()).isEqualTo(1);
        assertThat(Ticks.of(Duration.ofSeconds(1)).value()).isEqualTo(20);
        assertThat(Ticks.ofSeconds(1).toDuration()).isEqualTo(Duration.ofSeconds(1));
        assertThat(Ticks.zero().toDuration()).isEqualTo(Duration.ZERO);
        assertThatThrownBy(() -> Ticks.of(Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unboundConfigModelRefusesReload() {
        com.ultikits.zero.kernel.config.ConfigModel model =
                new com.ultikits.zero.kernel.config.ConfigModel() {};
        assertThatThrownBy(model::reload).isInstanceOf(IllegalStateException.class);
    }
}
