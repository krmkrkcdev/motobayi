package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.application.port.WarrantyRuleRepository;
import com.motobayi.catalog.domain.WarrantyRule;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class WarrantyRuleRepositoryAdapter implements WarrantyRuleRepository {

    private final WarrantyRuleJpa rules;

    WarrantyRuleRepositoryAdapter(WarrantyRuleJpa rules) {
        this.rules = rules;
    }

    @Override
    public List<WarrantyRule> findByModel(UUID modelId) {
        return rules.findByModelId(modelId).stream().map(WarrantyRuleEntity::toDomain).toList();
    }

    @Override
    public Optional<WarrantyRule> findById(UUID id) {
        return rules.findById(id).map(WarrantyRuleEntity::toDomain);
    }

    @Override
    public void save(WarrantyRule rule) {
        WarrantyRuleEntity entity = rules.findById(rule.id()).orElse(null);
        if (entity == null) {
            entity = WarrantyRuleEntity.newFrom(rule);
        } else {
            if (entity.version() != rule.version()) {
                throw new ConcurrencyConflictException("Garanti kuralı", rule.id().toString());
            }
            entity.apply(rule);
        }
        rules.saveAndFlush(entity);
    }

    @Override
    public void delete(WarrantyRule rule) {
        rules.deleteById(rule.id());
    }
}
