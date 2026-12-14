package com.ultikits.zero.testfixtures.progressive;

import com.ultikits.zero.kernel.data.Column;
import com.ultikits.zero.kernel.data.Entity;
import com.ultikits.zero.kernel.data.Table;

/** A minimal entity for the lazy data-store test. */
@Table("progressive_entities")
public final class ProgressiveEntity extends Entity<String> {

    @Column("name")
    private String name;

    public ProgressiveEntity() {}

    public ProgressiveEntity(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }
}
