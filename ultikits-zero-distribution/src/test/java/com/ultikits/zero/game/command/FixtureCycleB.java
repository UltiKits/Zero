package com.ultikits.zero.game.command;

import com.ultikits.zero.kernel.runtime.FixtureCycleA;

/** Negative fixture: the other half of a slice dependency cycle. */
public final class FixtureCycleB {
    public FixtureCycleA back() {
        return new FixtureCycleA();
    }
}
