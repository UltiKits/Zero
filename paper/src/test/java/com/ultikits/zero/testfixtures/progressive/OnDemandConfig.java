package com.ultikits.zero.testfixtures.progressive;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;

/** A configuration model bound on demand through Zero.config(Class). */
@ConfigFile("on-demand.yml")
public final class OnDemandConfig extends ConfigModel {

    @Entry(path = "value", comment = "A value the test edits before reload.")
    private int value = 7;

    public int value() {
        return value;
    }
}
