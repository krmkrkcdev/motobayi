package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.domain.DistributorPolicy;
import com.motobayi.catalog.domain.PhotoPolicy;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "distributor_policy")
class DistributorPolicyEntity {

    @Id
    private UUID distributorId;
    private boolean preApprovalRequired;
    @Enumerated(EnumType.STRING)
    private PhotoPolicy photoPolicy;
    private java.math.BigDecimal laborVatRate;
    private int claimSubmissionDays;
    @Version
    private Long version;

    protected DistributorPolicyEntity() {
    }

    static DistributorPolicyEntity newFrom(DistributorPolicy p) {
        DistributorPolicyEntity e = new DistributorPolicyEntity();
        e.distributorId = p.distributorId();
        e.apply(p);
        return e;
    }

    void apply(DistributorPolicy p) {
        preApprovalRequired = p.preApprovalRequired();
        photoPolicy = p.photoPolicy();
        laborVatRate = p.laborVatRate();
        claimSubmissionDays = p.claimSubmissionDays();
    }

    long version() {
        return version == null ? 0 : version;
    }

    DistributorPolicy toDomain() {
        return new DistributorPolicy(distributorId, preApprovalRequired, photoPolicy, laborVatRate, claimSubmissionDays, version());
    }
}
