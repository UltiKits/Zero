package com.ultikits.zero.kernel.fixtures;

final class ServiceLoaderFixture {
    Object load() {
        return java.util.ServiceLoader.load(Object.class);
    }
}
