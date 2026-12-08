package com.ultikits.zero.kernel.fixtures;

final class PrintStackTraceFixture {
    void run() {
        try {
            throw new IllegalStateException("boom");
        } catch (IllegalStateException exception) {
            exception.printStackTrace();
        }
    }
}
