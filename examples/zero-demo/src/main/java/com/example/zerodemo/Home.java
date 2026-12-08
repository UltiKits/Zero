package com.example.zerodemo;

import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;
import org.bukkit.Location;
import org.bukkit.World;

/** One saved home. The identifier is a UUID string; owner and name form the natural key. */
@Table("homes")
public final class Home extends Entity<String> {

    @Column("owner")
    private String owner;

    @Column("name")
    private String name;

    @Column("world")
    private String world;

    @Column("x")
    private double x;

    @Column("y")
    private double y;

    @Column("z")
    private double z;

    @Column("yaw")
    private float yaw;

    @Column("pitch")
    private float pitch;

    public Home() {}

    public Home(String owner, String name, Location location) {
        this.owner = owner;
        this.name = name;
        this.world = location.getWorld() == null ? "" : location.getWorld().getName();
        this.x = location.getX();
        this.y = location.getY();
        this.z = location.getZ();
        this.yaw = location.getYaw();
        this.pitch = location.getPitch();
    }

    public String owner() {
        return owner;
    }

    public String name() {
        return name;
    }

    public String world() {
        return world;
    }

    public Location location(World world) {
        return new Location(world, x, y, z, yaw, pitch);
    }
}
