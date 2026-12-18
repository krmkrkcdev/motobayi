package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.domain.PartGroup;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "part_group")
class PartGroupEntity {

    @Id
    private UUID id;
    private UUID distributorId;
    private String code;
    private String name;

    protected PartGroupEntity() {
    }

    static PartGroupEntity from(PartGroup g) {
        PartGroupEntity e = new PartGroupEntity();
        e.id = g.id();
        e.distributorId = g.distributorId();
        e.code = g.code();
        e.name = g.name();
        return e;
    }

    PartGroup toDomain() {
        return new PartGroup(id, distributorId, code, name);
    }
}
