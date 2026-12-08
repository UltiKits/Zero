package com.ultikits.zero.platform.paper.ui.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.game.text.Messages;
import com.ultikits.zero.game.ui.Button;
import com.ultikits.zero.game.ui.Confirm;
import com.ultikits.zero.game.ui.Form;
import com.ultikits.zero.game.ui.Menu;
import com.ultikits.zero.game.ui.Notice;
import com.ultikits.zero.kernel.text.Text;
import com.ultikits.zero.platform.paper.item.internal.MessagesItemRenderer;
import com.ultikits.zero.platform.paper.runtime.internal.PaperRuntimeBackend;
import com.ultikits.zero.platform.paper.runtime.internal.PaperScheduler;
import com.ultikits.zero.platform.paper.text.internal.PaperTextBackend;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;
import org.mockbukkit.mockbukkit.simulate.entity.PlayerSimulation;

class PaperUiBackendTest {

    private ServerMock server;
    private PluginMock plugin;
    private PaperUiBackend backend;
    private RecordingPresenter presenter;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("ZeroUiTest");
        PaperRuntimeBackend runtime = new PaperRuntimeBackend(plugin);
        PaperScheduler scheduler = new PaperScheduler(runtime);
        Logger logger = Logger.getLogger("ui-backend-test");
        Messages messages =
                new Messages(
                        "ui-test",
                        new PaperTextBackend(logger),
                        Locale.US,
                        Path.of("build", "missing-messages"));
        presenter = new RecordingPresenter();
        backend =
                new PaperUiBackend(
                        plugin,
                        runtime,
                        scheduler,
                        messages,
                        new MessagesItemRenderer(messages),
                        presenter);
    }

    @AfterEach
    void tearDown() {
        backend.shutdown();
        MockBukkit.unmock();
    }

    @Test
    void twoBackendsDispatchOneMenuClickOnce() {
        PlayerMock player = server.addPlayer("Zoe");
        AtomicInteger clicks = new AtomicInteger();
        Menu menu =
                Menu.builder(Text.plain("Shared"), 1)
                        .button(
                                0,
                                Button.of(
                                        com.ultikits.zero.game.item.Items.builder(Material.STONE)
                                                .build(),
                                        ignored -> clicks.incrementAndGet()))
                        .build();
        PaperRuntimeBackend runtime = new PaperRuntimeBackend(plugin);
        PaperScheduler scheduler = new PaperScheduler(runtime);
        Logger logger = Logger.getLogger("ui-backend-test");
        Messages messages =
                new Messages(
                        "ui-test",
                        new PaperTextBackend(logger),
                        Locale.US,
                        Path.of("build", "missing-messages"));
        PaperUiBackend second =
                new PaperUiBackend(
                        plugin,
                        runtime,
                        scheduler,
                        messages,
                        new MessagesItemRenderer(messages),
                        new RecordingPresenter());
        try {
            backend.open(player, menu);
            player.simulateInventoryClick(0);
            assertThat(clicks).hasValue(1);
        } finally {
            second.shutdown();
        }
    }

    @Test
    void menusOpenDispatchAndClose() {
        PlayerMock player = server.addPlayer("Mia");
        java.util.concurrent.atomic.AtomicBoolean clicked =
                new java.util.concurrent.atomic.AtomicBoolean();
        Menu menu =
                Menu.builder(Text.plain("Menu"), 3)
                        .button(
                                4,
                                Button.of(
                                        com.ultikits.zero.game.item.Items.builder(Material.STONE)
                                                .build(),
                                        ignored -> clicked.set(true)))
                        .build();
        backend.open(player, menu);
        assertThat(player.getOpenInventory().getTopInventory().getSize()).isEqualTo(27);
        player.simulateInventoryClick(4);
        assertThat(clicked).isTrue();
        backend.close(player);
    }

    @Test
    void noticeUsesADialog() {
        PlayerMock player = server.addPlayer("Ada");
        backend.notice(player, Notice.plain("Hello"));
        assertThat(presenter.shown).hasSize(1);
    }

    @Test
    void confirmationUsesADialog() {
        PlayerMock player = server.addPlayer("Grace");
        backend.confirm(
                player,
                Confirm.builder(Text.plain("Sure?"), Text.plain("Continue?"))
                        .onConfirm(value -> {})
                        .onCancel(value -> {})
                        .build());
        assertThat(presenter.shown).hasSize(1);
    }

    @Test
    void refreshingButtonsKeepTheMenuOpenAndRenderInPlace() {
        PlayerMock player = server.addPlayer("Rae");
        AtomicBoolean clicked = new AtomicBoolean();
        com.ultikits.zero.game.item.ItemSpec filled =
                com.ultikits.zero.game.item.Items.builder(Material.EMERALD).build();
        Menu menu =
                Menu.builder(Text.plain("Refresh"), 1)
                        .button(
                                0,
                                Button.refresh(
                                        com.ultikits.zero.game.item.Items.builder(Material.STONE)
                                                .build(),
                                        viewer -> {
                                            clicked.set(true);
                                            backend.update(
                                                    viewer,
                                                    Menu.builder(Text.plain("Refresh"), 1)
                                                            .button(1, Button.of(filled, p -> {}))
                                                            .build());
                                        }))
                        .build();
        backend.open(player, menu);
        player.simulateInventoryClick(0);

        assertThat(clicked).isTrue();
        assertThat(backend.isOpen(player)).isTrue();
        assertThat(backend.current(player).orElseThrow().button(1)).isPresent();
    }

    @Test
    void sessionsCanBeInspectedAndClosed() {
        PlayerMock player = server.addPlayer("Ivy");
        assertThat(backend.isOpen(player)).isFalse();
        assertThat(backend.current(player)).isEmpty();

        backend.open(player, Menu.builder(Text.plain("Menu"), 1).build());
        assertThat(backend.isOpen(player)).isTrue();
        assertThat(backend.current(player)).isPresent();

        backend.close(player);
        assertThat(backend.isOpen(player)).isFalse();
        assertThat(backend.current(player)).isEmpty();
    }

    @Test
    void formCancelRunsTheConfiguredAction() {
        PlayerMock player = server.addPlayer("Nina");
        AtomicBoolean cancelled = new AtomicBoolean();
        backend.form(
                player,
                Form.builder(Text.plain("Cancel"))
                        .text("name", Text.plain("Name"), false)
                        .onCancel(viewer -> cancelled.set(true))
                        .onSubmit(values -> {})
                        .build());

        presenter.shown.get(0).onCancel().run();
        assertThat(cancelled).isTrue();
    }

    @Test
    void formUsesADialog() {
        PlayerMock player = server.addPlayer("Linus");
        backend.form(
                player,
                Form.builder(Text.plain("Tell me"))
                        .text("name", Text.plain("Name"), true)
                        .onSubmit(values -> {})
                        .build());
        assertThat(presenter.shown).hasSize(1);
    }

    @Test
    void typedFormFieldsReachTheDialogModel() {
        PlayerMock player = server.addPlayer("Linus");
        backend.form(
                player,
                Form.builder(Text.plain("Configure"))
                        .toggle("enabled", Text.plain("Enabled"), true)
                        .number("amount", Text.plain("Amount"), 1, 64, 1, 8)
                        .choice(
                                "mode",
                                Text.plain("Mode"),
                                List.of(
                                        new Form.Option("buy", Text.plain("Buy")),
                                        new Form.Option("sell", Text.plain("Sell"))),
                                "buy")
                        .onSubmit(values -> {})
                        .build());

        List<UiDialog.Field> fields = presenter.shown.get(0).fields();
        assertThat(fields).hasSize(3);
        assertThat(fields.get(0).source()).isInstanceOf(Form.ToggleField.class);
        assertThat(fields.get(1).source()).isInstanceOf(Form.NumberField.class);
        assertThat(fields.get(2).source()).isInstanceOf(Form.ChoiceField.class);
        assertThat(fields.get(2).options()).hasSize(2);
        assertThat(fields.get(2).options().get(0).id()).isEqualTo("buy");
    }

    @Test
    void clicksCarryTheirKind() {
        PlayerMock player = server.addPlayer("Nora");
        java.util.concurrent.atomic.AtomicReference<com.ultikits.zero.game.ui.ClickKind> seen =
                new java.util.concurrent.atomic.AtomicReference<>();
        Menu menu =
                Menu.builder(Text.plain("Kinds"), 1)
                        .button(
                                0,
                                Button.of(
                                        com.ultikits.zero.game.item.Items.builder(Material.STONE)
                                                .build(),
                                        (viewer, kind) -> seen.set(kind)))
                        .build();
        backend.open(player, menu);

        new PlayerSimulation(player)
                .simulateInventoryClick(player.getOpenInventory(), ClickType.RIGHT, 0);

        assertThat(seen).hasValue(com.ultikits.zero.game.ui.ClickKind.RIGHT);
    }

    @Test
    void menuCloseActionRunsOnceAndOnlyForARealClose() {
        PlayerMock player = server.addPlayer("Pia");
        AtomicInteger closed = new AtomicInteger();
        Menu menu =
                Menu.builder(Text.plain("Close"), 1)
                        .button(
                                0,
                                Button.of(
                                        com.ultikits.zero.game.item.Items.builder(Material.STONE)
                                                .build(),
                                        ignored -> {}))
                        .onClose(viewer -> closed.incrementAndGet())
                        .build();

        backend.open(player, menu);
        backend.update(player, menu);
        assertThat(closed).hasValue(0);

        player.closeInventory();
        assertThat(closed).hasValue(1);

        backend.close(player);
        backend.close(player);
        assertThat(closed).hasValue(1);
    }

    @Test
    void updateRendersInPlace() {
        PlayerMock player = server.addPlayer("Owen");
        Menu first =
                Menu.builder(Text.plain("First"), 1)
                        .button(
                                0,
                                Button.of(
                                        com.ultikits.zero.game.item.Items.builder(Material.STONE)
                                                .build(),
                                        ignored -> {}))
                        .build();
        Menu second =
                Menu.builder(Text.plain("Second"), 1)
                        .button(
                                0,
                                Button.of(
                                        com.ultikits.zero.game.item.Items.builder(Material.DIAMOND)
                                                .build(),
                                        ignored -> {}))
                        .build();
        backend.open(player, first);

        backend.update(player, second);

        assertThat(player.getOpenInventory().getTopInventory().getItem(0).getType())
                .isEqualTo(Material.DIAMOND);
    }

    private static final class RecordingPresenter implements DialogPresenter {

        private final List<UiDialog> shown = new ArrayList<>();

        @Override
        public void show(Player player, UiDialog dialog) {
            shown.add(dialog);
        }

        @Override
        public void close(Player player) {}
    }
}
