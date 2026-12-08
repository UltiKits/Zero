package com.ultikits.zero.testfixtures.demo;

import com.ultikits.zero.kernel.runtime.Component;
import com.ultikits.zero.kernel.runtime.PlayerCache;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Exercises every supported {@link PlayerCache} shape. */
@Component
public final class CachedComponent {

    public static final Map<UUID, String> SESSIONS = new ConcurrentHashMap<>();
    public static final Set<UUID> SEEN = ConcurrentHashMap.newKeySet();
    public static final Map<String, UUID> OWNERS = new ConcurrentHashMap<>();

    @PlayerCache private final Map<UUID, String> sessions = SESSIONS;
    @PlayerCache private final Set<UUID> seen = SEEN;
    @PlayerCache private final Map<String, UUID> owners = OWNERS;
}
