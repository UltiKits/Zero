package com.example.zeroplain;

import com.ultikits.zero.Zero;
import com.ultikits.zero.platform.paper.PaperPlatform;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * An ordinary {@link JavaPlugin} that uses Zero without extending {@code ZeroPlugin}. It passes
 * its platform to the builder; the declarations grow one line at a time and the manual lifecycle
 * owns the instance.
 */
public final class PlainPlugin extends JavaPlugin {

    private Zero zero;

    @Override
    public void onEnable() {
        // The catalog lives in the data folder, so an ordinary plugin ships and copies it itself.
        saveResource("messages/en.yml", false);
        zero =
                Zero.builder(this, PaperPlatform.create(this))
                        .command(GreetCommand.class)
                        .config(PlainConfig.class)
                        .enable();
    }

    @Override
    public void onDisable() {
        Zero current = zero;
        zero = null;
        if (current != null) {
            current.close();
        }
    }
}
