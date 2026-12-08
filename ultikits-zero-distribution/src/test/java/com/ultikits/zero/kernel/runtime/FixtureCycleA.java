package com.ultikits.zero.kernel.runtime;

import com.ultikits.zero.game.command.FixtureCycleB;

/** Negative fixture: one half of a slice dependency cycle. */
public final class FixtureCycleA {
    public FixtureCycleB next() {
        return new FixtureCycleB();
    }
}
