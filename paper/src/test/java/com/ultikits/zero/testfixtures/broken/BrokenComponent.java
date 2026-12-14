package com.ultikits.zero.testfixtures.broken;

import com.ultikits.zero.kernel.runtime.Component;

@Component
public final class BrokenComponent {

    public BrokenComponent(MissingDependency missing) {}
}
