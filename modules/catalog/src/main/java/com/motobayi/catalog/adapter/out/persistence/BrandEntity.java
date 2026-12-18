package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.domain.Brand;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "brand")
class BrandEntity {

    @Id
    private UUID id;
    private UUID distributorId;
    private String code;
    private String name;
    private boolean active;
    @Version
    private Long version;

    protected BrandEntity() {
    }

    static BrandEntity newFrom(Brand b) {
        BrandEntity e = new BrandEntity();
        e.id = b.id();
        e.distributorId = b.distributorId();
        e.code = b.code();
        e.apply(b);
        return e;
    }

    void apply(Brand b) {
        name = b.name();
        active = b.active();
    }

    long version() {
        return version == null ? 0 : version;
    }

    Brand toDomain() {
        return new Brand(id, distributorId, code, name, active, version());
    }
}
