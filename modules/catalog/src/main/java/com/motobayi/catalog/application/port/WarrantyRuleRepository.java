package com.motobayi.catalog.application.port;

import com.motobayi.catalog.domain.WarrantyRule;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WarrantyRuleRepository {

    List<WarrantyRule> findByModel(UUID modelId);

    Optional<WarrantyRule> findById(UUID id);

    void save(WarrantyRule rule);

    void delete(WarrantyRule rule);
}
