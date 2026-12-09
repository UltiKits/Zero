package com.ultikits.zero.platform.universal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.platform.paper.PaperPlatform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

class UniversalPlatformTest {

    private PluginMock plugin;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("ZeroUniversal");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void selectsPaperWhenFoliaIsAbsent() {
        assertThat(UniversalPlatform.isFolia()).isFalse();
        assertThat(UniversalPlatform.create(plugin)).isInstanceOf(PaperPlatform.class);
    }

    @Test
    void rejectsANullPlugin() {
        assertThatThrownBy(() -> UniversalPlatform.create(null))
                .isInstanceOf(NullPointerException.class);
    }
}
