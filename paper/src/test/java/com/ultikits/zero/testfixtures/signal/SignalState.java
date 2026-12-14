package com.ultikits.zero.testfixtures.signal;

import com.ultikits.zero.api.runtime.signal.ReadOnlySignal;
import com.ultikits.zero.api.runtime.signal.Signal;
import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.PostConstruct;
import com.ultikits.zero.kernel.runtime.PreDestroy;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** A component that owns a small signal graph created from the injected root scope. */
@Component
public final class SignalState {

    public static final List<String> EVENTS = new CopyOnWriteArrayList<>();
    public static volatile SignalState INSTANCE;
    public static volatile boolean FAIL_CLEANUP;

    private final SignalScope signals;
    private final Signal<Integer> stock;
    private final ReadOnlySignal<String> label;

    @Autowired
    public SignalState(SignalScope signals) {
        this.signals = signals;
        this.stock = signals.state(10);
        this.label = signals.computed(ref -> "stock=" + stock.get());
        INSTANCE = this;
    }

    @PostConstruct
    void start() {
        signals.effect(
                ref -> {
                    EVENTS.add("effect:" + ref.watch(label));
                    ref.onDispose(
                            () -> {
                                if (FAIL_CLEANUP) {
                                    throw new IllegalStateException("cleanup failure");
                                }
                                EVENTS.add("cleanup");
                            });
                });
    }

    @PreDestroy
    void stop() {
        EVENTS.add("preDestroy");
        stock.set(0);
    }

    public SignalScope signals() {
        return signals;
    }

    public Signal<Integer> stock() {
        return stock;
    }

    public ReadOnlySignal<String> label() {
        return label;
    }
}
