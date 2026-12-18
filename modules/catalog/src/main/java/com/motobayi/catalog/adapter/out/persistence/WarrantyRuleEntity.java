package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.domain.WarrantyRule;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "warranty_rule")
class WarrantyRuleEntity {

    @Id
    private UUID id;
    private UUID modelId;
    private UUID partGroupId;
    private int months;
    private Integer maxKm;
    @Version
    private Long version;

    protected WarrantyRuleEntity() {
    }

    static WarrantyRuleEntity newFrom(WarrantyRule r) {
        WarrantyRuleEntity e = new WarrantyRuleEntity();
        e.id = r.id();
        e.modelId = r.modelId();
        e.partGroupId = r.partGroupId();
        e.apply(r);
        return e;
    }

    void apply(WarrantyRule r) {
        months = r.months();
        maxKm = r.maxKm();
    }

    long version() {
        return version == null ? 0 : version;
    }

    WarrantyRule toDomain() {
        return new WarrantyRule(id, modelId, partGroupId, months, maxKm, version());
    }
}
