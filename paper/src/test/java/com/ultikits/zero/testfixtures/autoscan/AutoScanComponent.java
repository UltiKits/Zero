package com.ultikits.zero.testfixtures.autoscan;

import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.PostConstruct;
import com.ultikits.zero.kernel.runtime.PreDestroy;
import java.util.concurrent.atomic.AtomicInteger;

/** A component that only the default package scan can discover. */
@Component
public final class AutoScanComponent {

    public static final AtomicInteger INITIALISED = new AtomicInteger();
    public static final AtomicInteger DESTROYED = new AtomicInteger();

    @PostConstruct
    void init() {
        INITIALISED.incrementAndGet();
    }

    @PreDestroy
    void destroy() {
        DESTROYED.incrementAndGet();
    }
}
