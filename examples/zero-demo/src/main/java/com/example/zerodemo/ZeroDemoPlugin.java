package com.example.zerodemo;

import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.ZeroPlugin;

/** A minimal plugin: one command, one config file and one message catalog. */
public final class ZeroDemoPlugin extends ZeroPlugin {

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.zerodemo").messages("messages");
    }
}
