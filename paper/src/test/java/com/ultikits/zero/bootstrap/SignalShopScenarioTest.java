package com.ultikits.zero.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.ZeroException;
import com.ultikits.zero.platform.paper.PaperPlatform;
import com.ultikits.zero.testfixtures.demo.TestPlugin;
import com.ultikits.zero.testfixtures.scenario.CartRegistry;
import com.ultikits.zero.testfixtures.scenario.ShopState;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * A realistic shop scenario: configuration-driven price, global stock, a per-player cart in a child
 * scope, a derived total that watches the global price, batching and disposal on quit.
 */
class SignalShopScenarioTest {

    private ServerMock server;
    private TestPlugin plugin;
    private Zero zero;

    @BeforeEach
    void setUp() throws IOException {
        server = MockBukkit.mock();
        plugin =
                MockBukkit.loadWith(
                        TestPlugin.class,
                        new PluginDescriptionFile(
                                "ZeroScenario", "1.0.0", TestPlugin.class.getName()));
        Path config = plugin.getDataFolder().toPath().resolve("scenario.yml");
        Files.createDirectories(config.getParent());
        Files.writeString(config, "shop:\n  price: 12\n  stock: 5\n", StandardCharsets.UTF_8);
        ShopState.EVENTS.clear();
        ShopState.INSTANCE = null;
        CartRegistry.TOTALS.clear();
        CartRegistry.RUNS.clear();
        CartRegistry.INSTANCE = null;
    }

    @AfterEach
    void tearDown() {
        if (zero != null) {
            zero.close();
        }
        MockBukkit.unmock();
    }

    @Test
    void shopAndCartScenario() throws IOException {
        zero =
                Zero.builder(plugin, PaperPlatform.create(plugin))
                        .scan("com.ultikits.zero.testfixtures.scenario")
                        .enable();

        ShopState shop = ShopState.INSTANCE;
        CartRegistry carts = CartRegistry.INSTANCE;
        assertThat(shop).isNotNull();
        assertThat(carts).isNotNull();
        assertThat(shop.price().get()).isEqualTo(12);
        assertThat(shop.stock().get()).isEqualTo(5);
        assertThat(ShopState.EVENTS).contains("soldOut=false");

        PlayerMock player = server.addPlayer("Ada");
        UUID playerId = player.getUniqueId();
        CartRegistry.Cart cart = carts.cart(playerId);
        assertThat(cart.total().get()).isEqualTo(12);
        assertThat(CartRegistry.TOTALS).containsEntry(playerId, 12);
        assertThat(CartRegistry.RUNS).containsEntry(playerId, 1);

        cart.quantity().set(3);
        assertThat(cart.total().get()).isEqualTo(36);
        assertThat(CartRegistry.TOTALS).containsEntry(playerId, 36);

        Path config = plugin.getDataFolder().toPath().resolve("scenario.yml");
        Files.writeString(config, "shop:\n  price: 20\n  stock: 5\n", StandardCharsets.UTF_8);
        zero.reload();
        assertThat(shop.price().get()).isEqualTo(20);
        assertThat(cart.total().get()).isEqualTo(60);
        assertThat(CartRegistry.TOTALS).containsEntry(playerId, 60);

        int runs = CartRegistry.RUNS.get(playerId);
        cart.scope()
                .batch(
                        () -> {
                            cart.quantity().set(4);
                            cart.quantity().set(5);
                        });
        assertThat(CartRegistry.RUNS).containsEntry(playerId, runs + 1);
        assertThat(cart.total().get()).isEqualTo(100);

        assertThat(shop.buy(2)).isTrue();
        assertThat(shop.stock().get()).isEqualTo(3);
        assertThat(shop.buy(4)).isFalse();
        assertThat(shop.soldOut().get()).isFalse();
        assertThat(shop.buy(3)).isTrue();
        assertThat(shop.soldOut().get()).isTrue();
        assertThat(ShopState.EVENTS).contains("soldOut=true");

        player.disconnect();
        assertThat(carts.cartOf(playerId)).isEmpty();
        assertSignalDisposed(cart.total()::get);

        zero.close();
        assertSignalDisposed(shop.price()::get);
    }

    private static void assertSignalDisposed(
            org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(ZeroException.class)
                .satisfies(
                        failure ->
                                assertThat(((ZeroException) failure).code())
                                        .isSameAs(ErrorCode.SIGNAL_DISPOSED));
    }
}
