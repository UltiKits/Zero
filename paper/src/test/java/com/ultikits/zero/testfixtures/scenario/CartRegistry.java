package com.ultikits.zero.testfixtures.scenario;

import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Signal;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.PlayerCache;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One child scope per player. The {@code @PlayerCache} field plus {@link Cart#close()} releases the
 * scope when the player quits, without a hand-written quit listener.
 */
@Component
public final class CartRegistry {

    public static final Map<UUID, Integer> TOTALS = new ConcurrentHashMap<>();
    public static final Map<UUID, Integer> RUNS = new ConcurrentHashMap<>();
    public static volatile CartRegistry INSTANCE;

    private final SignalScope signals;
    private final ShopState shop;

    @PlayerCache private final Map<UUID, Cart> carts = new ConcurrentHashMap<>();

    @Autowired
    public CartRegistry(SignalScope signals, ShopState shop) {
        this.signals = signals;
        this.shop = shop;
        INSTANCE = this;
    }

    public Cart cart(UUID player) {
        return carts.computeIfAbsent(
                player,
                id -> {
                    SignalScope scope = signals.fork("cart-" + id);
                    Signal<Integer> quantity = scope.state(1);
                    ReadOnlySignal<Integer> total =
                            scope.computed(ref -> ref.watch(quantity) * ref.watch(shop.price()));
                    scope.effect(
                            ref -> {
                                TOTALS.put(id, ref.watch(total));
                                RUNS.merge(id, 1, Integer::sum);
                            });
                    return new Cart(scope, quantity, total);
                });
    }

    public Optional<Cart> cartOf(UUID player) {
        return Optional.ofNullable(carts.get(player));
    }

    public void closeCart(UUID player) {
        Cart cart = carts.remove(player);
        if (cart != null) {
            cart.close();
        }
    }

    public record Cart(SignalScope scope, Signal<Integer> quantity, ReadOnlySignal<Integer> total)
            implements AutoCloseable {

        @Override
        public void close() {
            scope.close();
        }
    }
}
