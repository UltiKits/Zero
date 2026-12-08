package com.example.zerodemo;

import com.ultikits.zero.Zero;
import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.Scheduled;

/** A scheduled component method; the runtime owns the task and cancels it on close. */
@Component
public final class Heartbeat {

    private final Zero zero;

    public Heartbeat(Zero zero) {
        this.zero = zero;
    }

    @Scheduled(delayKey = "demo.heartbeat-delay", periodKey = "demo.heartbeat")
    void heartbeat() {
        zero.logger().fine("Zero demo heartbeat");
    }
}
