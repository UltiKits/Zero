package com.ultikits.zero.testfixtures.progressive;

import com.ultikits.zero.api.entry.Platform;
import com.ultikits.zero.api.entry.PlatformFactory;
import com.ultikits.zero.platform.paper.PaperPlatform;
import org.bukkit.plugin.java.JavaPlugin;

/** An ordinary JavaPlugin that carries its own platform factory. */
public class PlainPlugin extends JavaPlugin implements PlatformFactory {

    @Override
    public Platform create() {
        return PaperPlatform.create(this);
    }
}
