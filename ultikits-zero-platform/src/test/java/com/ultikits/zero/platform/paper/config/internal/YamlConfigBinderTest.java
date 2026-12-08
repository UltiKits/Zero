package com.ultikits.zero.platform.paper.config.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.Range;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

class YamlConfigBinderTest {

    private PluginMock plugin;
    private Path file;

    @BeforeEach
    void setUp() throws IOException {
        MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("ConfigTest");
        Files.createDirectories(plugin.getDataFolder().toPath());
        file = plugin.getDataFolder().toPath().resolve("config.yml");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void flatDottedKeysAreRead() throws IOException {
        Files.writeString(
                file, "shop.max-items: 99\nshop.enabled: false\n", StandardCharsets.UTF_8);
        DemoConfig config = new DemoConfig();
        new YamlConfigBinder(plugin).bind(config, DemoConfig.class);
        assertThat(config.maxItems()).isEqualTo(99);
        assertThat(config.enabled()).isFalse();
    }

    @Test
    void nestedKeysAreRead() throws IOException {
        Files.writeString(
                file, "shop:\n  max-items: 42\n  enabled: true\n", StandardCharsets.UTF_8);
        DemoConfig config = new DemoConfig();
        new YamlConfigBinder(plugin).bind(config, DemoConfig.class);
        assertThat(config.maxItems()).isEqualTo(42);
        assertThat(config.enabled()).isTrue();
    }

    @Test
    void nestedAndFlatSpellingsConflict() throws IOException {
        Files.writeString(
                file, "shop:\n  max-items: 42\nshop.max-items: 42\n", StandardCharsets.UTF_8);
        assertThatThrownBy(
                        () -> new YamlConfigBinder(plugin).bind(new DemoConfig(), DemoConfig.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONFIG_DUPLICATE_KEY));
    }

    @Test
    void missingKeysAreWrittenWithCommentsAndUnknownKeysSurvive() throws IOException {
        Files.writeString(file, "unknown: keep\n", StandardCharsets.UTF_8);
        DemoConfig config = new DemoConfig();
        new YamlConfigBinder(plugin).bind(config, DemoConfig.class);
        String written = Files.readString(file, StandardCharsets.UTF_8);
        assertThat(written).contains("unknown: keep").contains("# Maximum items");
    }

    @Test
    void reloadKeepsTheOldSnapshotOnFailure() throws IOException {
        Files.writeString(file, "shop.max-items: 10\n", StandardCharsets.UTF_8);
        DemoConfig config = new DemoConfig();
        new YamlConfigBinder(plugin).bind(config, DemoConfig.class);
        assertThat(config.maxItems()).isEqualTo(10);

        Files.writeString(file, "shop.max-items: 999\n", StandardCharsets.UTF_8);
        assertThatThrownBy(config::reload).isInstanceOf(ZeroException.class);
        assertThat(config.maxItems()).isEqualTo(10);
    }

    @Test
    void uuidAndDurationFieldsAreBound() throws IOException {
        Files.writeString(
                file,
                "typed.owner: 00000000-0000-0000-0000-0000000000ab\ntyped.timeout: 45s\n",
                StandardCharsets.UTF_8);
        TypedConfig config = new TypedConfig();

        new YamlConfigBinder(plugin).bind(config, TypedConfig.class);

        assertThat(config.owner())
                .isEqualTo(UUID.fromString("00000000-0000-0000-0000-0000000000ab"));
        assertThat(config.timeout()).isEqualTo(Duration.ofSeconds(45));
    }

    @Test
    void missingSiblingsAreMergedIntoOneBlock() {
        new YamlConfigBinder(plugin).bind(new TypedConfig(), TypedConfig.class);

        String written = readFile();
        assertThat(written).contains("typed:").contains("owner:").contains("timeout: 30s");
        assertThat(written.split("typed:", -1)).hasSize(2);

        TypedConfig reloaded = new TypedConfig();
        new YamlConfigBinder(plugin).bind(reloaded, TypedConfig.class);
        assertThat(reloaded.timeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(reloaded.owner())
                .isEqualTo(UUID.fromString("00000000-0000-0000-0000-0000000000ab"));
    }

    @Test
    void everyFieldErrorIsReportedWithoutChangingTheModelOrFile() throws IOException {
        String original = "shop.max-items: 999\nshop.enabled: maybe\n";
        Files.writeString(file, original, StandardCharsets.UTF_8);
        DemoConfig config = new DemoConfig();

        assertThatThrownBy(() -> new YamlConfigBinder(plugin).bind(config, DemoConfig.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception -> {
                            ZeroException failure = (ZeroException) exception;
                            assertThat(failure.diagnostics()).hasSize(2);
                            assertThat(failure.diagnostics())
                                    .extracting(diagnostic -> diagnostic.location())
                                    .anyMatch(location -> location.endsWith("shop.max-items"))
                                    .anyMatch(location -> location.endsWith("shop.enabled"));
                        });
        assertThat(config.maxItems()).isEqualTo(16);
        assertThat(config.enabled()).isTrue();
        assertThat(readFile()).isEqualTo(original);
    }

    @Test
    void typedCollectionsAndDecimalRangesAreBound() throws IOException {
        Files.writeString(
                file,
                """
                typed:
                  ids: [00000000-0000-0000-0000-0000000000ab]
                  tags: [alpha, beta]
                  delays: [1s, 2m]
                  ratio: 0.5
                """,
                StandardCharsets.UTF_8);
        CollectionConfig config = new CollectionConfig();

        new YamlConfigBinder(plugin).bind(config, CollectionConfig.class);

        assertThat(config.ids())
                .containsExactly(UUID.fromString("00000000-0000-0000-0000-0000000000ab"));
        assertThat(config.tags()).containsExactlyInAnyOrder("alpha", "beta");
        assertThat(config.delays()).containsExactly(Duration.ofSeconds(1), Duration.ofMinutes(2));
        assertThat(config.ratio()).isEqualTo(0.5);
    }

    @Test
    void decimalRangeIsNotTruncated() throws IOException {
        Files.writeString(file, "typed.ratio: 1.5\n", StandardCharsets.UTF_8);

        assertThatThrownBy(
                        () ->
                                new YamlConfigBinder(plugin)
                                        .bind(new CollectionConfig(), CollectionConfig.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONFIG_VALIDATION_FAILED));
    }

    @Test
    void invalidUuidAndDurationAreRejected() throws IOException {
        Files.writeString(file, "typed.owner: not-a-uuid\n", StandardCharsets.UTF_8);
        assertThatThrownBy(
                        () ->
                                new YamlConfigBinder(plugin)
                                        .bind(new TypedConfig(), TypedConfig.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        exception ->
                                assertThat(((ZeroException) exception).code())
                                        .isEqualTo(ErrorCode.CONFIG_VALIDATION_FAILED));
    }

    private String readFile() {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    @ConfigFile("config.yml")
    public static final class TypedConfig extends ConfigModel {

        @Entry(path = "typed.owner")
        private UUID owner = UUID.fromString("00000000-0000-0000-0000-0000000000ab");

        @Entry(path = "typed.timeout", comment = "How long to wait")
        private Duration timeout = Duration.ofSeconds(30);

        UUID owner() {
            return owner;
        }

        Duration timeout() {
            return timeout;
        }
    }

    @ConfigFile("config.yml")
    public static final class CollectionConfig extends ConfigModel {

        @Entry(path = "typed.ids")
        private List<UUID> ids = List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"));

        @Entry(path = "typed.tags")
        private Set<String> tags = Set.of("default");

        @Entry(path = "typed.delays")
        private List<Duration> delays = List.of(Duration.ofSeconds(1));

        @Entry(path = "typed.ratio")
        @Range(min = 0, max = 1)
        private double ratio = 0.5;

        List<UUID> ids() {
            return ids;
        }

        Set<String> tags() {
            return tags;
        }

        List<Duration> delays() {
            return delays;
        }

        double ratio() {
            return ratio;
        }
    }

    @ConfigFile("config.yml")
    public static final class DemoConfig extends ConfigModel {

        @Entry(path = "shop.max-items", comment = "Maximum items")
        @Range(min = 1, max = 100)
        private int maxItems = 16;

        @Entry(path = "shop.enabled")
        private boolean enabled = true;

        int maxItems() {
            return maxItems;
        }

        boolean enabled() {
            return enabled;
        }
    }
}
