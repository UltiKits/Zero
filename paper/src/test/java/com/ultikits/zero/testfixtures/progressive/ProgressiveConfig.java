package com.ultikits.zero.testfixtures.progressive;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import java.util.concurrent.atomic.AtomicInteger;

/** A configuration model declared explicitly with the builder. */
@ConfigFile("progressive.yml")
public final class ProgressiveConfig extends ConfigModel {

    public static final AtomicInteger BOUND = new AtomicInteger();

    @Entry(path = "greeting", comment = "Greeting prefix.")
    private String greeting = "Hello";

    public String greeting() {
        return greeting;
    }

    @Override
    protected void onBound() {
        BOUND.incrementAndGet();
    }
}
