package com.ultikits.zero.testfixtures.hooked;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import java.util.concurrent.atomic.AtomicInteger;

/** A bound configuration that counts its reload hook invocations. */
@ConfigFile("hooked.yml")
public final class HookedConfig extends ConfigModel {

    public static final AtomicInteger RELOADS = new AtomicInteger();

    public static final AtomicInteger BOUND_VALUES = new AtomicInteger();

    @Entry(path = "value")
    private int value = 1;

    public int value() {
        return value;
    }

    @Override
    protected void onReload() {
        RELOADS.incrementAndGet();
        BOUND_VALUES.set(value);
    }
}
