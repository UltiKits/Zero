package com.ultikits.zero.kernel.fixtures;

import com.ultikits.zero.api.fixtures.ApiFixture;

/** Negative fixture: kernel must not depend on the game layer. */
public final class KernelGameFixture {
    public final ApiFixture game = new ApiFixture();
}
