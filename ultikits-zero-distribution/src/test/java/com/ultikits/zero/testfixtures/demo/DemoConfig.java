package com.ultikits.zero.testfixtures.demo;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.NotEmpty;
import com.ultikits.zero.kernel.config.Pattern;
import com.ultikits.zero.kernel.config.Range;

@ConfigFile("config.yml")
public final class DemoConfig extends ConfigModel {

    @Entry(path = "demo.enabled", comment = "Enable the demo feature.")
    private boolean enabled = true;

    @Entry(path = "demo.max", comment = "Maximum demo count.")
    @Range(min = 1, max = 10)
    private int max = 5;

    @Entry(path = "demo.greeting")
    @Pattern("[A-Za-z ]+")
    @NotEmpty
    private String greeting = "Hello";

    public boolean enabled() {
        return enabled;
    }

    public int max() {
        return max;
    }

    public String greeting() {
        return greeting;
    }
}
