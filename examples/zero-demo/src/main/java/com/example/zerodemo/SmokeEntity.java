package com.example.zerodemo;

import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

@Table("zero_smoke")
public final class SmokeEntity extends Entity<String> {

    @Column("name")
    private String name;

    public SmokeEntity() {}

    public SmokeEntity(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }
}
