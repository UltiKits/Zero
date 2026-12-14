package com.ultikits.zero.testfixtures.signal;

import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Component;

/** Proves that a signal-owning component is injected like any other container bean. */
@Component
public final class SignalConsumer {

    public static volatile SignalConsumer INSTANCE;

    private final SignalState state;

    @Autowired
    public SignalConsumer(SignalState state) {
        this.state = state;
        INSTANCE = this;
    }

    public SignalState state() {
        return state;
    }
}
