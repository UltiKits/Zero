package com.ultikits.zero.kernel.runtime.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.ultikits.zero.kernel.runtime.Autowired;
import com.ultikits.zero.kernel.runtime.Diagnostics;
import com.ultikits.zero.kernel.runtime.ErrorCode;
import com.ultikits.zero.kernel.runtime.PlayerCache;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class PlayerCacheRegistryTest {

    private static final Logger LOGGER = Logger.getLogger("player-cache-test");

    @Test
    void purgesEverySupportedShape() {
        UUID player = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Caches caches = new Caches();
        caches.sessions.put(player, "leaving");
        caches.sessions.put(other, "staying");
        caches.identifiers.add(player);
        caches.identifiers.add(other);
        caches.byName.put("leaving", player);
        caches.byName.put("staying", other);

        Diagnostics diagnostics = new Diagnostics();
        PlayerCacheRegistry registry = PlayerCacheRegistry.create(Set.of(caches), diagnostics);
        assertThat(diagnostics.all()).isEmpty();
        assertThat(registry.size()).isEqualTo(3);

        registry.purge(player, LOGGER);

        assertThat(caches.sessions).containsOnlyKeys(other);
        assertThat(caches.identifiers).containsExactly(other);
        assertThat(caches.byName).containsOnlyKeys("staying");
    }

    @Test
    void closesAutoCloseableValuesAndKeysWhenPurged() {
        UUID player = UUID.randomUUID();
        ClosingCaches caches = new ClosingCaches();
        CloseableValue byKey = new CloseableValue();
        CloseableValue byValue = new CloseableValue();
        caches.byId.put(player, byKey);
        caches.byOwner.put(byValue, player);

        PlayerCacheRegistry registry =
                PlayerCacheRegistry.create(Set.of(caches), new Diagnostics());
        registry.purge(player, LOGGER);

        assertThat(byKey.closed).isTrue();
        assertThat(byValue.closed).isTrue();
        assertThat(caches.byId).isEmpty();
        assertThat(caches.byOwner).isEmpty();
    }

    @Test
    void failingAutoCloseableDoesNotStopOtherEntries() {
        UUID player = UUID.randomUUID();
        FailingCaches caches = new FailingCaches();
        CloseableValue failing = new CloseableValue(true);
        CloseableValue good = new CloseableValue(false);
        caches.failing.put(player, failing);
        caches.good.put(player, good);

        PlayerCacheRegistry registry =
                PlayerCacheRegistry.create(Set.of(caches), new Diagnostics());
        registry.purge(player, LOGGER);

        assertThat(failing.closed).isTrue();
        assertThat(good.closed).isTrue();
        assertThat(caches.failing).isEmpty();
        assertThat(caches.good).isEmpty();
    }

    @Test
    void reportsUnsupportedShapes() {
        Diagnostics diagnostics = new Diagnostics();
        PlayerCacheRegistry registry =
                PlayerCacheRegistry.create(Set.of(new Broken()), diagnostics);

        assertThat(registry.size()).isZero();
        assertThat(diagnostics.all())
                .hasSize(4)
                .allMatch(
                        diagnostic ->
                                diagnostic.code() == ErrorCode.CONTAINER_INVALID_PLAYER_CACHE);
    }

    @Test
    void reportsNullUnmodifiableAndAutowiredFields() {
        Diagnostics diagnostics = new Diagnostics();
        PlayerCacheRegistry registry =
                PlayerCacheRegistry.create(Set.of(new Problematic()), diagnostics);

        assertThat(registry.size()).isEqualTo(1);
        assertThat(diagnostics.all()).hasSize(1);
        registry.purge(UUID.randomUUID(), LOGGER);
        assertThat(registry.size()).isEqualTo(1);
    }

    static final class Caches {

        @PlayerCache private final Map<UUID, String> sessions = new HashMap<>();
        @PlayerCache private final Set<UUID> identifiers = new HashSet<>();
        @PlayerCache private final Map<String, UUID> byName = new HashMap<>();
    }

    static final class Broken {

        @PlayerCache private final Map<String, String> names = new HashMap<>();
        @PlayerCache private final Set<String> rawNames = new HashSet<>();
        @PlayerCache private final Map<UUID, String> declaredOnly = null;
        @PlayerCache private static final Map<UUID, String> STATIC = new HashMap<>();
    }

    static final class Problematic {

        @PlayerCache @Autowired private final Map<UUID, String> injected = new HashMap<>();
        @PlayerCache private final Map<UUID, String> immutable = Map.of();
    }

    static final class ClosingCaches {

        @PlayerCache private final Map<UUID, CloseableValue> byId = new HashMap<>();
        @PlayerCache private final Map<CloseableValue, UUID> byOwner = new HashMap<>();
    }

    static final class FailingCaches {

        @PlayerCache private final Map<UUID, CloseableValue> failing = new HashMap<>();
        @PlayerCache private final Map<UUID, CloseableValue> good = new HashMap<>();
    }

    static final class CloseableValue implements AutoCloseable {

        private final boolean failing;
        boolean closed;

        CloseableValue() {
            this(false);
        }

        CloseableValue(boolean failing) {
            this.failing = failing;
        }

        @Override
        public void close() {
            closed = true;
            if (failing) {
                throw new IllegalStateException("cannot close");
            }
        }
    }
}
