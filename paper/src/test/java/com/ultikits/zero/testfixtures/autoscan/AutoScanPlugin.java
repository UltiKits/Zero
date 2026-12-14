package com.ultikits.zero.testfixtures.autoscan;

import com.ultikits.zero.Zero;
import com.ultikits.zero.platform.paper.ZeroPlugin;

/** The minimal plugin shape: only the base class, no methods. */
public class AutoScanPlugin extends ZeroPlugin {

    public static Zero OBSERVED;

    @Override
    protected void onZeroEnabled(Zero zero) {
        OBSERVED = zero;
    }
}
