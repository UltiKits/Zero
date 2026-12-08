package com.example.zerodemo;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.NotEmpty;
import java.time.Duration;
import java.util.UUID;

@ConfigFile("config.yml")
public final class DemoConfig extends ConfigModel {

    @Entry(path = "demo.greeting", comment = "The line shown by /spawn.")
    @NotEmpty
    private String greeting = "Welcome to the server!";

    @Entry(path = "demo.welcome", comment = "The join message; <player> is the player name.")
    @NotEmpty
    private String welcome = "<green><player> joined the demo.";

    @Entry(path = "demo.welcome-delay", comment = "Delay before the welcome message.")
    private Duration welcomeDelay = Duration.ofSeconds(1);

    @Entry(path = "demo.owner", comment = "The demo owner UUID.")
    private UUID owner = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Entry(path = "demo.shop-title", comment = "The item browser title.")
    private String shopTitle = "<dark_gray>Demo items";

    public String greeting() {
        return greeting;
    }

    public String welcome() {
        return welcome;
    }

    public Duration welcomeDelay() {
        return welcomeDelay;
    }

    public UUID owner() {
        return owner;
    }

    public String shopTitle() {
        return shopTitle;
    }
}
