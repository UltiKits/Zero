package com.ultikits.zero.api.fixtures;

import com.ultikits.zero.kernel.runtime.internal.FixtureInternal;

/** Negative fixture: another slice must not import kernel.runtime.internal. */
public final class ApiInternalLeakFixture {
    public final FixtureInternal internal = new FixtureInternal();
}
