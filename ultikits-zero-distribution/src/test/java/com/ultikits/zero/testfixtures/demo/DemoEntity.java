package com.ultikits.zero.testfixtures.demo;

import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

@Table("demo_entities")
public final class DemoEntity extends Entity<String> {

    @Column("name")
    private String name;

    public DemoEntity() {}

    public DemoEntity(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }
}
