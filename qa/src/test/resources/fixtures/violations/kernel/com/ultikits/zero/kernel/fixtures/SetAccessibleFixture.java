package com.ultikits.zero.kernel.fixtures;

final class SetAccessibleFixture {
    void run() throws Exception {
        Object.class.getDeclaredMethod("toString").setAccessible(true);
    }
}
