package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.domain.VehicleCategory;
import com.motobayi.catalog.domain.VehicleModel;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "vehicle_model")
class VehicleModelEntity {

    @Id
    private UUID id;
    private UUID brandId;
    private String code;
    private String name;
    @Enumerated(EnumType.STRING)
    private VehicleCategory category;
    private Integer engineCc;
    private boolean active;
    @Version
    private Long version;

    protected VehicleModelEntity() {
    }

    static VehicleModelEntity newFrom(VehicleModel m) {
        VehicleModelEntity e = new VehicleModelEntity();
        e.id = m.id();
        e.brandId = m.brandId();
        e.code = m.code();
        e.apply(m);
        return e;
    }

    void apply(VehicleModel m) {
        name = m.name();
        category = m.category();
        engineCc = m.engineCc();
        active = m.active();
    }

    long version() {
        return version == null ? 0 : version;
    }

    VehicleModel toDomain() {
        return new VehicleModel(id, brandId, code, name, category, engineCc, active, version());
    }
}
