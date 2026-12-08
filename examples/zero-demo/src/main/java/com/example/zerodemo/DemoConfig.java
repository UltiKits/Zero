package com.example.zerodemo;

import com.ultikits.zero.kernel.config.ConfigFile;
import com.ultikits.zero.kernel.config.ConfigModel;
import com.ultikits.zero.kernel.config.Entry;
import com.ultikits.zero.kernel.config.NotEmpty;
import com.ultikits.zero.kernel.config.Range;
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

    @Entry(path = "demo.heartbeat-ticks", comment = "Heartbeat period in ticks (20 per second).")
    @Range(min = 20, max = 72_000)
    private int heartbeatTicks = 1200;

    @Entry(path = "demo.heartbeat-delay", comment = "Heartbeat initial delay in ticks.")
    @Range(min = 0, max = 72_000)
    private int heartbeatDelay = 20;

    private String shopTitleSnapshot;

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
        if (shopTitleSnapshot == null) {
            shopTitleSnapshot = shopTitle;
        }
        return shopTitleSnapshot;
    }

    public int heartbeatTicks() {
        return heartbeatTicks;
    }

    public int heartbeatDelay() {
        return heartbeatDelay;
    }

    /**
     * Invalidates derived state after a reload; {@code Zero.reload()} has already installed the new
     * field values, so the next read rebuilds the snapshot from them.
     */
    @Override
    protected void onReload() {
        shopTitleSnapshot = null;
    }
}
