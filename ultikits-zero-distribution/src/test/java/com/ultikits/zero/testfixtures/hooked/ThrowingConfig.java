package com.ultikits.zero.testfixtures.hooked;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;

/** A bound configuration whose reload hook can be made to fail. */
@ConfigFile("throwing.yml")
public final class ThrowingConfig extends ConfigModel {

    public static volatile boolean failOnReload;

    @Entry(path = "value")
    private int value = 2;

    public int value() {
        return value;
    }

    @Override
    protected void onReload() {
        if (failOnReload) {
            throw new IllegalStateException("hook failed on purpose");
        }
    }
}
