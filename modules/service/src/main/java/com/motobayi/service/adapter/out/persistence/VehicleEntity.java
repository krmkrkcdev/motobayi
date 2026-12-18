package com.motobayi.service.adapter.out.persistence;

import com.motobayi.service.domain.Vehicle;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "vehicle")
class VehicleEntity {

    @Id
    private UUID id;
    private String vin;
    private UUID modelId;
    private UUID distributorId;
    private String plate;
    private LocalDate warrantyStart;
    private int lastKm;
    private UUID registeredBy;
    @Version
    private Long version;

    protected VehicleEntity() {
    }

    static VehicleEntity newFrom(Vehicle v) {
        VehicleEntity e = new VehicleEntity();
        e.id = v.id();
        e.vin = v.vin();
        e.modelId = v.modelId();
        e.distributorId = v.distributorId();
        e.warrantyStart = v.warrantyStart();
        e.registeredBy = v.registeredBy();
        e.apply(v);
        return e;
    }

    void apply(Vehicle v) {
        plate = v.plate();
        lastKm = v.lastKm();
    }

    long version() {
        return version == null ? 0 : version;
    }

    Vehicle toDomain() {
        return new Vehicle(id, vin, modelId, distributorId, plate, warrantyStart, lastKm, registeredBy, version());
    }
}
