package com.ultikits.zero.testfixtures.progressive.scan;

import com.ultikits.zero.kernel.runtime.Component;
import java.util.concurrent.atomic.AtomicInteger;

/** Found by the package scan and also declared explicitly in the dedupe test. */
@Component
public final class ScannedComponent {

    public static final AtomicInteger CONSTRUCTED = new AtomicInteger();

    public ScannedComponent() {
        CONSTRUCTED.incrementAndGet();
    }
}
