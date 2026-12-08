package com.ultikits.zero.kernel.fixtures;

import com.ultikits.zero.game.fixtures.GameFixture;

/** Negative fixture: kernel must not depend on the game layer. */
public final class KernelGameFixture {
    public final GameFixture game = new GameFixture();
}
