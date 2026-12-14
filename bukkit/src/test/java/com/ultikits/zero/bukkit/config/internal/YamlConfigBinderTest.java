package com.ultikits.zero.bukkit.config.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.Range;
import com.ultikits.zero.kernel.config.spi.ConfigConverter;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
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

    @Test
    void customConvertersReadScalarsAndCollections() throws IOException {
        Files.writeString(
                file,
                "custom:\n  color: \"#aabbcc\"\n  palette:\n    - \"#111111\"\n    - \"#222222\"\n",
                StandardCharsets.UTF_8);
        CustomConfig config = new CustomConfig();
        new YamlConfigBinder(plugin, Map.of(Hex.class, HEX)).bind(config, CustomConfig.class);

        assertThat(config.color().value).isEqualTo("#aabbcc");
        assertThat(config.palette())
                .extracting(hex -> hex.value)
                .containsExactly("#111111", "#222222");
    }

    @Test
    void aConverterFailureIsReportedWithThePath() throws IOException {
        Files.writeString(file, "custom:\n  color: red\n", StandardCharsets.UTF_8);
        assertThatThrownBy(
                        () ->
                                new YamlConfigBinder(plugin, Map.of(Hex.class, HEX))
                                        .bind(new CustomConfig(), CustomConfig.class))
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        failure ->
                                assertThat(((ZeroException) failure).code())
                                        .isEqualTo(ErrorCode.CONFIG_VALIDATION_FAILED));
    }

    @Test
    void saveWritesCurrentValuesAndPreservesCommentsAndUnknownKeys() throws IOException {
        Files.writeString(
                file,
                "# top comment\nshop:\n  max-items: 2 # inline\n  enabled: false\nunknown: keep\n",
                StandardCharsets.UTF_8);
        DemoConfig config = new DemoConfig();
        new YamlConfigBinder(plugin).bind(config, DemoConfig.class);

        config.maxItems(42);
        config.enabled(true);
        config.save();

        String written = readFile();
        assertThat(written).contains("# top comment").contains("unknown: keep");
        assertThat(written).contains("max-items: 42 # inline").contains("enabled: true");

        DemoConfig reloaded = new DemoConfig();
        new YamlConfigBinder(plugin).bind(reloaded, DemoConfig.class);
        assertThat(reloaded.maxItems()).isEqualTo(42);
        assertThat(reloaded.enabled()).isTrue();
    }

    @Test
    void saveValidatesBeforeWriting() throws IOException {
        Files.writeString(
                file, "shop:\n  max-items: 2\n  enabled: false\n", StandardCharsets.UTF_8);
        DemoConfig config = new DemoConfig();
        new YamlConfigBinder(plugin).bind(config, DemoConfig.class);
        String before = readFile();

        config.maxItems(0);
        assertThatThrownBy(config::save).isInstanceOf(ZeroException.class);
        assertThat(readFile()).isEqualTo(before);
    }

    @Test
    void saveFailsBeforeBinding() {
        assertThatThrownBy(() -> new DemoConfig().save()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void saveReportsAnUnwritableFile() throws IOException {
        Files.writeString(
                file, "shop:\n  max-items: 2\n  enabled: false\n", StandardCharsets.UTF_8);
        DemoConfig config = new DemoConfig();
        new YamlConfigBinder(plugin).bind(config, DemoConfig.class);
        Files.delete(file);
        Files.createDirectory(file);

        assertThatThrownBy(config::save)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        failure ->
                                assertThat(((ZeroException) failure).code())
                                        .isEqualTo(ErrorCode.CONFIG_NOT_WRITABLE));
    }

    @Test
    void bukkitValueTypesAreReadAndWritten() throws IOException {
        MockBukkit.getMock().addSimpleWorld("world");
        Files.writeString(
                file,
                "bukkit:\n  material: DIAMOND\n  key: \"minecraft:stone\"\n  world: \"world\"\n",
                StandardCharsets.UTF_8);
        BukkitConfig config = new BukkitConfig();
        new YamlConfigBinder(plugin).bind(config, BukkitConfig.class);

        assertThat(config.material()).isEqualTo(Material.DIAMOND);
        assertThat(config.key()).isEqualTo(NamespacedKey.minecraft("stone"));
        assertThat(config.world()).isNotNull();
        assertThat(config.world().getName()).isEqualTo("world");

        config.save();
        String written = readFile();
        assertThat(written).contains("material: DIAMOND").contains("key: minecraft:stone");
        assertThat(written).contains("world: world");
    }

    @Test
    void onBoundRunsOnceAfterTheInitialBind() throws IOException {
        Files.writeString(file, "", StandardCharsets.UTF_8);
        HookedConfig config = new HookedConfig();

        new YamlConfigBinder(plugin).bind(config, HookedConfig.class);
        assertThat(config.bound).isEqualTo(1);
        assertThat(config.reloaded).isZero();

        config.reload();
        assertThat(config.bound).isEqualTo(1);
        assertThat(config.reloaded).isEqualTo(1);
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

    public static final class Hex {

        private final String value;

        Hex(String value) {
            this.value = value;
        }
    }

    private static final ConfigConverter<Hex> HEX =
            new ConfigConverter<>() {
                @Override
                public Hex read(Object raw) {
                    if (!(raw instanceof String value) || !value.matches("#[0-9a-fA-F]{6}")) {
                        throw new IllegalArgumentException("expected a hex color");
                    }
                    return new Hex(value);
                }

                @Override
                public Object write(Hex value) {
                    return value.value;
                }
            };

    @ConfigFile("config.yml")
    public static final class CustomConfig extends ConfigModel {

        @Entry(path = "custom.color")
        private Hex color = new Hex("#000000");

        @Entry(path = "custom.palette")
        private List<Hex> palette = List.of(new Hex("#ffffff"));

        Hex color() {
            return color;
        }

        List<Hex> palette() {
            return palette;
        }
    }

    @ConfigFile("config.yml")
    public static final class BukkitConfig extends ConfigModel {

        @Entry(path = "bukkit.material")
        private Material material = Material.STONE;

        @Entry(path = "bukkit.key")
        private NamespacedKey key = NamespacedKey.minecraft("stone");

        @Entry(path = "bukkit.world")
        private World world;

        Material material() {
            return material;
        }

        NamespacedKey key() {
            return key;
        }

        World world() {
            return world;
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

        void maxItems(int value) {
            this.maxItems = value;
        }

        void enabled(boolean value) {
            this.enabled = value;
        }
    }

    @ConfigFile("config.yml")
    public static final class HookedConfig extends ConfigModel {

        int bound;
        int reloaded;

        @Override
        protected void onBound() {
            bound++;
        }

        @Override
        protected void onReload() {
            reloaded++;
        }
    }
}
