package com.ultikits.zero.testfixtures.scenario;

import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Signal;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.Range;
import com.ultikits.zero.kernel.runtime.Autowired;

/**
 * The shop configuration; the price is published as a signal and refreshed by {@link #onReload()}.
 */
@ConfigFile("scenario.yml")
public final class ScenarioConfig extends ConfigModel {

    @Entry(path = "shop.price", comment = "Unit price in coins.")
    @Range(min = 1, max = 1000)
    private int price = 10;

    @Entry(path = "shop.stock", comment = "Initial stock for a restart.")
    @Range(min = 0, max = 1000)
    private int stock = 5;

    private final Signal<Integer> priceSignal;

    @Autowired
    public ScenarioConfig(SignalScope signals) {
        this.priceSignal = signals.state(price);
    }

    @Override
    protected void onBound() {
        syncPrice();
    }

    @Override
    protected void onReload() {
        syncPrice();
    }

    private void syncPrice() {
        priceSignal.set(price);
    }

    public ReadOnlySignal<Integer> price() {
        return priceSignal;
    }

    public int stock() {
        return stock;
    }
}
