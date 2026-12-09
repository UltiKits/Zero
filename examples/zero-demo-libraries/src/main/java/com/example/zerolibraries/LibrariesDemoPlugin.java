package com.example.zerolibraries;

import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.ZeroPlugin;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.platform.universal.UniversalPlatform;

/** The same plugin shape, but Zero is resolved by Paper from Maven Central. */
public final class LibrariesDemoPlugin extends ZeroPlugin {

    @Override
    protected Platform platform() {
        return UniversalPlatform.create(this);
    }

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.zerolibraries");
    }
}
