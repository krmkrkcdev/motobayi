package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.domain.LaborOperation;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "labor_operation")
class LaborOperationEntity {

    @Id
    private UUID id;
    private UUID distributorId;
    private String code;
    private String name;
    private BigDecimal defaultHours;
    private boolean active;
    @Version
    private Long version;

    @ElementCollection
    @CollectionTable(name = "labor_operation_time", joinColumns = @JoinColumn(name = "operation_id"))
    @MapKeyColumn(name = "model_id")
    @Column(name = "standard_hours")
    private Map<UUID, BigDecimal> hoursByModel = new HashMap<>();

    protected LaborOperationEntity() {
    }

    static LaborOperationEntity newFrom(LaborOperation op) {
        LaborOperationEntity e = new LaborOperationEntity();
        e.id = op.id();
        e.distributorId = op.distributorId();
        e.code = op.code();
        e.apply(op);
        return e;
    }

    void apply(LaborOperation op) {
        name = op.name();
        defaultHours = op.defaultHours();
        active = op.active();
        hoursByModel.clear();
        hoursByModel.putAll(op.hoursByModel());
    }

    long version() {
        return version == null ? 0 : version;
    }

    LaborOperation toDomain() {
        return new LaborOperation(id, distributorId, code, name, defaultHours, hoursByModel, active, version());
    }
}
