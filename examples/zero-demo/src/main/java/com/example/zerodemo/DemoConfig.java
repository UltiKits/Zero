package com.example.zerodemo;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.NotEmpty;

@ConfigFile("config.yml")
public final class DemoConfig extends ConfigModel {

    @Entry(path = "spawn.greeting", comment = "The line shown by /spawn.")
    @NotEmpty
    private String greeting = "Welcome to the server!";

    public String greeting() {
        return greeting;
    }
}
