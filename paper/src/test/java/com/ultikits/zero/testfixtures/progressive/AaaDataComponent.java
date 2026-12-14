package com.ultikits.zero.testfixtures.progressive;

import com.ultikits.zero.kernel.data.DataStore;
import com.ultikits.zero.kernel.runtime.Component;

/**
 * Opens the data store during activation. The class name sorts before {@link ZzzBrokenComponent} so
 * the rollback test can prove a partially created store is closed.
 */
@Component
public final class AaaDataComponent {

    private final DataStore store;

    public AaaDataComponent(DataStore store) {
        this.store = store;
    }

    public DataStore store() {
        return store;
    }
}
