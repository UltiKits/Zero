package com.example.zerodemo;

import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Signal;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.Scheduled;

/**
 * A small signal graph: one writable stock value, one derived label, and a scheduled restock that
 * runs on the server thread. The component is a normal container bean; the scope is injected.
 */
@Component
public final class MarketStock {

    private final Signal<Integer> stock;
    private final ReadOnlySignal<String> label;

    @Autowired
    public MarketStock(SignalScope signals) {
        this.stock = signals.state(64);
        this.label = signals.computed(ref -> stock.get() + " items left");
    }

    @Scheduled(period = 200)
    void restock() {
        stock.update(current -> Math.min(64, current + 8));
    }

    public ReadOnlySignal<String> label() {
        return label;
    }
}
