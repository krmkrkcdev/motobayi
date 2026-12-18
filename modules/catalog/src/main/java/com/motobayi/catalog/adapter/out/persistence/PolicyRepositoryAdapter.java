package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.application.port.PolicyRepository;
import com.motobayi.catalog.domain.DistributorPolicy;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
class PolicyRepositoryAdapter implements PolicyRepository {

    private final DistributorPolicyJpa policies;

    PolicyRepositoryAdapter(DistributorPolicyJpa policies) {
        this.policies = policies;
    }

    @Override
    public Optional<DistributorPolicy> find(UUID distributorId) {
        return policies.findById(distributorId).map(DistributorPolicyEntity::toDomain);
    }

    @Override
    public void save(DistributorPolicy policy) {
        DistributorPolicyEntity entity = policies.findById(policy.distributorId()).orElse(null);
        if (entity == null) {
            entity = DistributorPolicyEntity.newFrom(policy);
        } else {
            if (entity.version() != policy.version()) {
                throw new ConcurrencyConflictException("Servis politikası", policy.distributorId().toString());
            }
            entity.apply(policy);
        }
        policies.saveAndFlush(entity);
    }
}
