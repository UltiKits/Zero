package com.ultikits.zero.testfixtures.scenario;

import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Signal;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.PostConstruct;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The global shop state: stock, the derived sold-out flag and the purchase transaction. */
@Component
public final class ShopState {

    public static final List<String> EVENTS = new CopyOnWriteArrayList<>();
    public static volatile ShopState INSTANCE;

    private final SignalScope signals;
    private final ScenarioConfig config;
    private final Signal<Integer> stock;
    private final ReadOnlySignal<Boolean> soldOut;

    @Autowired
    public ShopState(SignalScope signals, ScenarioConfig config) {
        this.signals = signals;
        this.config = config;
        this.stock = signals.state(config.stock());
        this.soldOut = signals.computed(ref -> stock.get() <= 0);
        INSTANCE = this;
    }

    @PostConstruct
    void start() {
        signals.effect(ref -> EVENTS.add("soldOut=" + ref.watch(soldOut)));
    }

    public boolean buy(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        boolean[] bought = {false};
        signals.batch(
                () -> {
                    int current = stock.get();
                    if (current >= quantity) {
                        stock.set(current - quantity);
                        bought[0] = true;
                    }
                });
        return bought[0];
    }

    public ReadOnlySignal<Integer> price() {
        return config.price();
    }

    public Signal<Integer> stock() {
        return stock;
    }

    public ReadOnlySignal<Boolean> soldOut() {
        return soldOut;
    }

    public ScenarioConfig config() {
        return config;
    }
}
