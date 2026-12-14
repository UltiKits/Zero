package com.ultikits.zero.bootstrap.fixtures;

import com.ultikits.zero.platform.paper.PaperPlatform;

/** Negative fixture: the composition root must not import an implementation module. */
public final class BootstrapPlatformFixture {

    public Class<?> implementation() {
        return PaperPlatform.class;
    }
}
