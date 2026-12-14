package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.Zero;
import com.ultikits.zero.api.runtime.ReloadReport;
import com.ultikits.zero.kernel.data.Repository;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.progressive.AaaDataComponent;
import com.ultikits.zero.testfixtures.progressive.BarePlugin;
import com.ultikits.zero.testfixtures.progressive.ConfigConsumer;
import com.ultikits.zero.testfixtures.progressive.CountingPlatform;
import com.ultikits.zero.testfixtures.progressive.GreetCommand;
import com.ultikits.zero.testfixtures.progressive.OnDemandConfig;
import com.ultikits.zero.testfixtures.progressive.PlainConfigModel;
import com.ultikits.zero.testfixtures.progressive.PlainPlugin;
import com.ultikits.zero.testfixtures.progressive.ProgressiveConfig;
import com.ultikits.zero.testfixtures.progressive.ProgressiveEntity;
import com.ultikits.zero.testfixtures.progressive.SignalComponent;
import com.ultikits.zero.testfixtures.progressive.ZzzBrokenComponent;
import com.ultikits.zero.testfixtures.progressive.scan.ScannedCommand;
import com.ultikits.zero.testfixtures.progressive.scan.ScannedComponent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

/** The progressive adoption contract: a plain JavaPlugin, opt-in declarations and lazy slices. */
class ProgressiveAdoptionTest {

    private ServerMock server;
    private PlainPlugin plugin;
    private Zero zero;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        PlainPlugin.class,
                        new PluginDescriptionFile(
                                "ProgressivePlain", "1.0.0", PlainPlugin.class.getName()));
        GreetCommand.RUNS.set(0);
        GreetCommand.CONSTRUCTED = false;
        ProgressiveConfig.BOUND.set(0);
        SignalComponent.CONSTRUCTED.set(0);
        SignalComponent.INITIALISED.set(0);
        SignalComponent.DESTROYED.set(0);
        ScannedComponent.CONSTRUCTED.set(0);
        ScannedCommand.RUNS.set(0);
        ConfigConsumer.OBSERVED = null;
    }

    @AfterEach
    void tearDown() {
        if (zero != null) {
            zero.close();
            zero = null;
        }
        MockBukkit.unmock();
    }

    @Test
    void bareBuilderWithoutDeclarationsStartsAndCreatesNothing() {
        CountingPlatform platform = countingPlatform();

        zero = Zero.builder(plugin, platform).enable();

        assertThat(zero.isRunning()).isTrue();
        assertThat(platform.text).hasValue(0);
        assertThat(platform.dataStore).hasValue(0);
        assertThat(platform.ui).hasValue(0);
        assertThat(platform.execution).hasValue(0);
        assertThat(platform.selection).hasValue(0);
        assertThat(platform.items).hasValue(0);
        assertThat(platform.commands).hasValue(0);
        assertThat(plugin.getDataFolder().toPath().resolve("data")).doesNotExist();

        zero.close();
        zero = null;
        assertThat(platform.close).hasValue(1);
    }

    @Test
    void messagesOnlyInitialisesTheTextSlice() {
        CountingPlatform platform = countingPlatform();
        zero = Zero.builder(plugin, platform).enable();

        assertThat(zero.messages()).isNotNull();
        assertThat(zero.messages()).isSameAs(zero.messages());

        assertThat(platform.text).hasValue(1);
        assertThat(platform.items).hasValue(0);
        assertThat(platform.dataStore).hasValue(0);
        assertThat(platform.ui).hasValue(0);
        assertThat(platform.selection).hasValue(0);
        assertThat(plugin.getDataFolder().toPath().resolve("data")).doesNotExist();
    }

    @Test
    void signalsOnlyDoesNotLoadTheCatalogOrTheDataStore() {
        CountingPlatform platform = countingPlatform();
        zero = Zero.builder(plugin, platform).enable();

        assertThat(zero.signals()).isNotNull();

        assertThat(platform.text).hasValue(0);
        assertThat(platform.items).hasValue(0);
        assertThat(platform.dataStore).hasValue(0);
        assertThat(platform.ui).hasValue(0);
    }

    @Test
    void executorsInitialiseOnFirstUseAndAreReused() {
        CountingPlatform platform = countingPlatform();
        zero = Zero.builder(plugin, platform).enable();

        assertThat(zero.executors()).isNotNull();
        assertThat(zero.executors()).isSameAs(zero.executors());

        assertThat(platform.execution).hasValue(1);
        assertThat(platform.text).hasValue(0);
        assertThat(platform.dataStore).hasValue(0);
        assertThat(platform.ui).hasValue(0);
    }

    @Test
    void uiAccessInitialisesTextItemsAndUiOnly() {
        CountingPlatform platform = countingPlatform();
        zero = Zero.builder(plugin, platform).enable();

        assertThat(zero.ui()).isNotNull();

        assertThat(platform.text).hasValue(1);
        assertThat(platform.items).hasValue(1);
        assertThat(platform.ui).hasValue(1);
        assertThat(platform.dataStore).hasValue(0);
        assertThat(platform.selection).hasValue(0);
    }

    @Test
    void dataAccessInitialisesOnlyTheStoreAndPersistsOnClose() throws IOException {
        CountingPlatform platform = countingPlatform();
        zero = Zero.builder(plugin, platform).enable();
        assertThat(plugin.getDataFolder().toPath().resolve("data")).doesNotExist();

        Repository<ProgressiveEntity, String> repository = zero.data(ProgressiveEntity.class);
        ProgressiveEntity saved = repository.save(new ProgressiveEntity("Ada"));

        assertThat(saved.id()).isNotBlank();
        assertThat(platform.dataStore).hasValue(1);
        assertThat(platform.text).hasValue(0);
        assertThat(platform.ui).hasValue(0);

        zero.close();
        zero = null;
        assertThat(
                        Files.readString(
                                plugin.getDataFolder()
                                        .toPath()
                                        .resolve("data/progressive_entities.json"),
                                StandardCharsets.UTF_8))
                .contains("Ada");
    }

    @Test
    void commandDeclarationInstallsWithoutAnyScan() {
        CountingPlatform platform = countingPlatform();

        zero = Zero.builder(plugin, platform).command(GreetCommand.class).enable();

        assertThat(GreetCommand.CONSTRUCTED).isTrue();
        assertThat(platform.commands).hasValue(1);
        assertThat(platform.text).hasValue(1);
        assertThat(platform.dataStore).hasValue(0);
        assertThat(platform.ui).hasValue(0);
        assertThat(server.getCommandMap().getCommand("greet")).isNotNull();
        assertThat(server.executeConsole("greet", "Alex").hasSucceeded()).isTrue();
        assertThat(GreetCommand.RUNS).hasValue(1);
    }

    @Test
    void componentDeclarationInitialisesOnlyTheInjectedSlices() {
        CountingPlatform platform = countingPlatform();

        zero = Zero.builder(plugin, platform).component(SignalComponent.class).enable();

        assertThat(SignalComponent.CONSTRUCTED).hasValue(1);
        assertThat(SignalComponent.INITIALISED).hasValue(1);
        assertThat(platform.text).hasValue(0);
        assertThat(platform.dataStore).hasValue(0);
        assertThat(platform.ui).hasValue(0);

        zero.close();
        zero = null;
        assertThat(SignalComponent.DESTROYED).hasValue(1);
    }

    @Test
    void configDeclarationIsBoundBeforeComponentsInstantiate() {
        CountingPlatform platform = countingPlatform();

        zero =
                Zero.builder(plugin, platform)
                        .config(ProgressiveConfig.class)
                        .component(ConfigConsumer.class)
                        .enable();

        assertThat(ProgressiveConfig.BOUND).hasValue(1);
        assertThat(ConfigConsumer.OBSERVED).isNotNull();
        assertThat(ConfigConsumer.OBSERVED.greeting()).isEqualTo("Hello");
        assertThat(platform.config).hasValue(1);
        assertThat(plugin.getDataFolder().toPath().resolve("progressive.yml")).exists();
    }

    @Test
    void undiscoveredConfigBindsOnDemandAndJoinsReload() throws IOException {
        CountingPlatform platform = countingPlatform();
        zero = Zero.builder(plugin, platform).enable();
        assertThat(platform.config).hasValue(0);

        OnDemandConfig config = zero.config(OnDemandConfig.class);
        assertThat(config.value()).isEqualTo(7);
        assertThat(platform.config).hasValue(1);
        Path file = plugin.getDataFolder().toPath().resolve("on-demand.yml");
        assertThat(file).exists();

        Files.writeString(file, "value: 9\n", StandardCharsets.UTF_8);
        ReloadReport report = zero.reload();

        assertThat(report.configs()).isEqualTo(1);
        assertThat(config.value()).isEqualTo(9);
    }

    @Test
    void explicitlyDeclaredAndScannedClassesAreInstalledOnce() {
        zero =
                Zero.builder(plugin, countingPlatform())
                        .component(ScannedComponent.class)
                        .command(ScannedCommand.class)
                        .scan("com.ultikits.zero.testfixtures.progressive.scan")
                        .enable();

        assertThat(ScannedComponent.CONSTRUCTED).hasValue(1);
        assertThat(server.getCommandMap().getCommand("scanned")).isNotNull();
        assertThat(server.executeConsole("scanned").hasSucceeded()).isTrue();
        assertThat(ScannedCommand.RUNS).hasValue(1);
    }

    @Test
    void plainBuilderResolvesThePlatformEntryInterface() {
        zero = Zero.builder(plugin).enable();

        assertThat(zero.isRunning()).isTrue();
    }

    @Test
    void plainBuilderWithoutAPlatformFactoryFailsWithAClearMessage() {
        BarePlugin bare =
                MockBukkit.loadWith(
                        BarePlugin.class,
                        new PluginDescriptionFile("Bare", "1.0.0", BarePlugin.class.getName()));

        assertThatThrownBy(() -> Zero.builder(bare))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PlatformFactory");
    }

    @Test
    void invalidExplicitDeclarationsFailFast() {
        CountingPlatform platform = countingPlatform();

        assertThatThrownBy(() -> Zero.builder(plugin, platform).command(String.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("@Command");
        assertThatThrownBy(() -> Zero.builder(plugin, platform).component(String.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("@Component");
        assertThatThrownBy(() -> Zero.builder(plugin, platform).config(PlainConfigModel.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("@ConfigFile");
    }

    @Test
    void dataStoreFirstUseMustRunOnTheGlobalThread() throws InterruptedException {
        zero = Zero.builder(plugin, countingPlatform()).enable();

        Throwable failure = offThread(zero::dataStore);

        assertThat(failure).isInstanceOf(ZeroException.class);
        assertThat(((ZeroException) failure).code()).isEqualTo(ErrorCode.LIFECYCLE_OFF_THREAD);
    }

    @Test
    void undiscoveredConfigBindingMustRunOnTheGlobalThread() throws InterruptedException {
        zero = Zero.builder(plugin, countingPlatform()).enable();

        Throwable failure = offThread(() -> zero.config(OnDemandConfig.class));

        assertThat(failure).isInstanceOf(ZeroException.class);
        assertThat(((ZeroException) failure).code()).isEqualTo(ErrorCode.LIFECYCLE_OFF_THREAD);
    }

    @Test
    void failedActivationClosesPartiallyCreatedServices() {
        CountingPlatform platform = countingPlatform();

        assertThatThrownBy(
                        () ->
                                Zero.builder(plugin, platform)
                                        .component(AaaDataComponent.class)
                                        .component(ZzzBrokenComponent.class)
                                        .enable())
                .isInstanceOf(ZeroException.class);

        assertThat(platform.dataStore).hasValue(1);
        assertThat(plugin.getDataFolder().toPath().resolve("data").resolve(".lock")).doesNotExist();
        assertThat(platform.close).hasValue(1);
    }

    private CountingPlatform countingPlatform() {
        return new CountingPlatform(PaperPlatform.create(plugin));
    }

    private static Throwable offThread(Runnable action) throws InterruptedException {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread =
                new Thread(
                        () -> {
                            try {
                                action.run();
                            } catch (Throwable throwable) {
                                failure.set(throwable);
                            }
                        },
                        "progressive-off-thread");
        thread.start();
        thread.join(5_000);
        assertThat(thread.isAlive()).as("off-thread action did not finish").isFalse();
        return failure.get();
    }
}
