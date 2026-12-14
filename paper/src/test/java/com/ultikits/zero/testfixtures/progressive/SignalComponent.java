package com.ultikits.zero.testfixtures.progressive;

import com.ultikits.zero.api.runtime.signal.SignalScope;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.PostConstruct;
import com.ultikits.zero.kernel.runtime.PreDestroy;
import java.util.concurrent.atomic.AtomicInteger;

/** A component that depends on the signal slice only. */
@Component
public final class SignalComponent {

    public static final AtomicInteger CONSTRUCTED = new AtomicInteger();
    public static final AtomicInteger INITIALISED = new AtomicInteger();
    public static final AtomicInteger DESTROYED = new AtomicInteger();

    private final SignalScope signals;

    public SignalComponent(SignalScope signals) {
        this.signals = signals;
        CONSTRUCTED.incrementAndGet();
    }

    public SignalScope signals() {
        return signals;
    }

    @PostConstruct
    void start() {
        INITIALISED.incrementAndGet();
    }

    @PreDestroy
    void stop() {
        DESTROYED.incrementAndGet();
    }
}
