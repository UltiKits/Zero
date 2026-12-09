package com.example.zerodemo;

import com.ultikits.zero.Zero;
import com.ultikits.zero.ZeroBuilder;
import com.ultikits.zero.ZeroPlugin;
import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.platform.universal.UniversalPlatform;
import com.ultikits.zero.kernel.data.Query;
import java.util.List;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * The demo plugin: one command, one config file, one message catalog, a home table, an item browser
 * and a scheduled heartbeat. It exercises every slice of the library without any framework host.
 */
public final class ZeroDemoPlugin extends ZeroPlugin {

    private Zero zero;

    @Override
    protected Platform platform() {
        return UniversalPlatform.create(this);
    }

    @Override
    protected void configure(ZeroBuilder builder) {
        builder.scan("com.example.zerodemo")
                .messages("messages")
                .data("data")
                .suggestion("homes", this::suggestHomes)
                // The provider receives the running instance, so the interval comes from the
                // bound configuration and a reload applies it without a restart.
                .scheduleTicks(
                        "demo.heartbeat",
                        zero -> zero.config(DemoConfig.class).heartbeatTicks())
                .scheduleTicks(
                        "demo.heartbeat-delay",
                        zero -> zero.config(DemoConfig.class).heartbeatDelay());
    }

    @Override
    protected void onZeroEnabled(Zero zero) {
        this.zero = zero;
    }

    @Override
    protected void onZeroDisabled(Zero zero) {
        this.zero = null;
    }

    private List<String> suggestHomes(CommandSender sender, String prefix) {
        if (!(sender instanceof Player player) || zero == null) {
            return List.of();
        }
        return zero.data(Home.class)
                .query(Query.where("owner", player.getUniqueId().toString()).orderBy("name"))
                .stream()
                .map(Home::name)
                .filter(name -> name.startsWith(prefix))
                .limit(50)
                .toList();
    }
}
