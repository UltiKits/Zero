package com.ultikits.zero.bukkit.runtime.selection.internal;

import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.World;

/** Shared validation and immutable query anchors for the Bukkit selection adapter. */
final class SelectionSupport {

    private SelectionSupport() {}

    static void requireRadius(double radius) {
        if (!Double.isFinite(radius) || radius < 0) {
            throw new IllegalArgumentException("radius must be finite and non-negative: " + radius);
        }
    }

    static String requirePermission(String permission) {
        Objects.requireNonNull(permission, "permission");
        if (permission.isBlank()) {
            throw new IllegalArgumentException("permission must not be blank");
        }
        return permission;
    }

    /** Captured world and coordinates; never exposes the caller's mutable {@link Location}. */
    record SpatialAnchor(World world, double x, double y, double z) {

        static SpatialAnchor of(Location location) {
            Objects.requireNonNull(location, "location");
            World world = Objects.requireNonNull(location.getWorld(), "location.world");
            return new SpatialAnchor(world, location.getX(), location.getY(), location.getZ());
        }

        boolean sameWorld(World other) {
            return other != null && world.getUID().equals(other.getUID());
        }

        double distanceSquared(Location location) {
            double dx = location.getX() - x;
            double dy = location.getY() - y;
            double dz = location.getZ() - z;
            return dx * dx + dy * dy + dz * dz;
        }

        Location toLocation() {
            return new Location(world, x, y, z);
        }
    }

    /** Captured world and chunk coordinates. */
    record ChunkAnchor(World world, int chunkX, int chunkZ) {

        static ChunkAnchor of(Location location) {
            Objects.requireNonNull(location, "location");
            World world = Objects.requireNonNull(location.getWorld(), "location.world");
            return new ChunkAnchor(world, location.getBlockX() >> 4, location.getBlockZ() >> 4);
        }

        boolean contains(int candidateX, int candidateZ, int radius) {
            long dx = (long) candidateX - chunkX;
            long dz = (long) candidateZ - chunkZ;
            return Math.abs(dx) <= radius && Math.abs(dz) <= radius;
        }

        long distanceSquared(int candidateX, int candidateZ) {
            long dx = (long) candidateX - chunkX;
            long dz = (long) candidateZ - chunkZ;
            return dx * dx + dz * dz;
        }
    }
}
