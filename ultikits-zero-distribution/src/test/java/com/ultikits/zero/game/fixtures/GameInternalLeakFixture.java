package com.ultikits.zero.game.fixtures;

import com.ultikits.zero.kernel.runtime.internal.FixtureInternal;

/** Negative fixture: another slice must not import kernel.runtime.internal. */
public final class GameInternalLeakFixture {
    public final FixtureInternal internal = new FixtureInternal();
}
