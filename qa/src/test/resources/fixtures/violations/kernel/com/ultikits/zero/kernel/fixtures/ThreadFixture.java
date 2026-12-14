package com.ultikits.zero.kernel.fixtures;

final class ThreadFixture {
    void run() {
        new Thread(() -> {}).start();
    }
}
