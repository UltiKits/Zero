package com.ultikits.zero.testfixtures.progressive;

import com.ultikits.zero.kernel.runtime.Component;

/** Fails activation because its dependency is not a component. */
@Component
public final class ZzzBrokenComponent {

    public ZzzBrokenComponent(MissingDependency missing) {}
}
