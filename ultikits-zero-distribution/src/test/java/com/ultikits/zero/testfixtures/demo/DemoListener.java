package com.ultikits.zero.testfixtures.demo;

import com.ultikits.zero.kernel.runtime.Component;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

@Component
public final class DemoListener implements Listener {

    public static final AtomicInteger JOINS = new AtomicInteger();

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        JOINS.incrementAndGet();
    }
}
