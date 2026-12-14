package com.ultikits.zero.testfixtures.steered;

import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.Scheduled;

/** A component whose period comes from a provider registered through the builder. */
@Component
public final class SteeredScheduled {

    @Scheduled(periodKey = "steered.period")
    void tick() {}
}
