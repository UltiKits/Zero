package com.example.zerolibraries;

import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.ZeroPlugin;

/** The same plugin shape, but Zero is resolved by Paper from Maven Central. */
public final class LibrariesDemoPlugin extends ZeroPlugin {

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.zerolibraries");
    }
}
