package com.ultikits.zero.testfixtures.steered;

import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.Scheduled;

/** A component whose delay and period both come from providers. */
@Component
public final class FullySteeredScheduled {

    @Scheduled(periodKey = "steered.period", delayKey = "steered.delay")
    void tick() {}
}
