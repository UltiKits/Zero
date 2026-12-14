package com.ultikits.zero.bukkit.runtime.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.api.runtime.spi.ListenerRegistrar;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

/** The Bukkit registration port: dispatch, priority, the cancelled policy and removal. */
class BukkitListenerRegistrarTest {

    private ServerMock server;
    private PluginMock plugin;
    private ListenerRegistrar registrar;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("ZeroListenerRegistrar");
        registrar = new BukkitListenerRegistrar(plugin);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void dispatchReachesTheExecutor() {
        List<String> seen = new ArrayList<>();
        registrar.register(
                ProbeEvent.class,
                EventPriority.NORMAL,
                false,
                event -> seen.add(event.getClass().getSimpleName()));

        server.getPluginManager().callEvent(new ProbeEvent());

        assertThat(seen).containsExactly("ProbeEvent");
    }

    @Test
    void priorityOrdersTheCallbacks() {
        List<String> order = new ArrayList<>();
        registrar.register(ProbeEvent.class, EventPriority.HIGH, false, event -> order.add("high"));
        registrar.register(ProbeEvent.class, EventPriority.LOW, false, event -> order.add("low"));
        registrar.register(
                ProbeEvent.class, EventPriority.MONITOR, false, event -> order.add("monitor"));

        server.getPluginManager().callEvent(new ProbeEvent());

        assertThat(order).containsExactly("low", "high", "monitor");
    }

    @Test
    void ignoreCancelledSkipsAnAlreadyCancelledEvent() {
        int[] handled = {0};
        registrar.register(ProbeEvent.class, EventPriority.NORMAL, false, event -> handled[0]++);
        registrar.register(
                CancelledProbeEvent.class, EventPriority.NORMAL, true, event -> handled[0] += 10);

        CancelledProbeEvent cancelled = new CancelledProbeEvent();
        cancelled.setCancelled(true);
        server.getPluginManager().callEvent(cancelled);

        assertThat(handled[0]).isZero();

        CancelledProbeEvent live = new CancelledProbeEvent();
        server.getPluginManager().callEvent(live);

        assertThat(handled[0]).isEqualTo(10);
    }

    @Test
    void removingOneRegistrationKeepsTheOther() {
        List<String> seen = new ArrayList<>();
        ListenerRegistrar.Registration first =
                registrar.register(
                        ProbeEvent.class,
                        EventPriority.NORMAL,
                        false,
                        event -> {
                            seen.add("first");
                        });
        registrar.register(
                ProbeEvent.class, EventPriority.NORMAL, false, event -> seen.add("second"));

        first.unregister();
        first.unregister();
        server.getPluginManager().callEvent(new ProbeEvent());

        assertThat(seen).containsExactly("second");
    }

    /** A minimal server event. */
    public static class ProbeEvent extends Event {

        private static final HandlerList HANDLERS = new HandlerList();

        public ProbeEvent() {
            super(false);
        }

        @Override
        public HandlerList getHandlers() {
            return HANDLERS;
        }

        @SuppressWarnings("unused")
        public static HandlerList getHandlerList() {
            return HANDLERS;
        }
    }

    /** A cancellable variant used for the ignoreCancelled check. */
    public static final class CancelledProbeEvent extends ProbeEvent implements Cancellable {

        private static final HandlerList HANDLERS = new HandlerList();

        private boolean cancelled;

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void setCancelled(boolean cancel) {
            this.cancelled = cancel;
        }

        @Override
        public HandlerList getHandlers() {
            return HANDLERS;
        }

        @SuppressWarnings("unused")
        public static HandlerList getHandlerList() {
            return HANDLERS;
        }
    }
}
