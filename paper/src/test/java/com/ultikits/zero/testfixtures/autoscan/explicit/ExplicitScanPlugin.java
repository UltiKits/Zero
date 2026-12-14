package com.ultikits.zero.testfixtures.autoscan.explicit;

import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.platform.paper.ZeroPlugin;

/**
 * A plugin whose components live outside its own package: the default scan finds nothing, and the
 * explicit prefix in {@link #configure(ZeroBuilder)} adds them.
 */
public class ExplicitScanPlugin extends ZeroPlugin {

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.ultikits.zero.testfixtures.autoscan");
    }
}
