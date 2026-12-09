package com.ultikits.zero.kernel.fixtures;

final class RelativeResourceFixture {
    Object load() {
        return getClass().getResource("relative.yml");
    }
}
