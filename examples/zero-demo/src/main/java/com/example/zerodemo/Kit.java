package com.example.zerodemo;

import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

/** A saved item: the icon column holds {@code Items.encode(stack)}. */
@Table("kits")
public final class Kit extends Entity<String> {

    @Column("owner")
    private String owner;

    @Column("icon")
    private String icon;

    public Kit() {}

    public Kit(String owner, String icon) {
        this.owner = owner;
        this.icon = icon;
    }

    public String owner() {
        return owner;
    }

    public String icon() {
        return icon;
    }
}
