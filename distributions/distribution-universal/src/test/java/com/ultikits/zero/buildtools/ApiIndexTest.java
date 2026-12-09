package com.ultikits.zero.buildtools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Enforces the generated API index, the public-type budget and the Javadoc contract. */
class ApiIndexTest {

    @Test
    void committedIndexMatchesPublicSources() throws IOException {
        String generated = ApiIndex.render();
        Path committed = ApiIndex.committedPath();
        if (Boolean.getBoolean("zero.api-index.write")) {
            Files.writeString(committed, generated, StandardCharsets.UTF_8);
            return;
        }
        assertThat(committed).as("compatibility/api-index.json").isRegularFile();
        assertThat(Files.readString(committed, StandardCharsets.UTF_8))
                .as(
                        "run ./mvnw -pl distributions/distribution-universal -am test -Dzero.api-index.write=true")
                .isEqualTo(generated);
    }

    @Test
    void publicSurfaceStaysWithinBudget() {
        assertThat(ApiIndex.collect()).hasSizeLessThanOrEqualTo(ApiIndex.MAX_TYPES);
        assertThat(ApiIndex.PLATFORM_TYPES)
                .contains("org.bukkit.entity.Player")
                .doesNotContain("org.bukkit.inventory.meta.ItemMeta");
    }
}
