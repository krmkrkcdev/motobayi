package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.application.port.LaborRepository;
import com.motobayi.catalog.domain.LaborOperation;
import com.motobayi.catalog.domain.LaborRate;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class LaborRepositoryAdapter implements LaborRepository {

    private final LaborOperationJpa operations;
    private final LaborRateJpa rates;

    LaborRepositoryAdapter(LaborOperationJpa operations, LaborRateJpa rates) {
        this.operations = operations;
        this.rates = rates;
    }

    @Override
    public List<LaborOperation> findOperations(UUID distributorId) {
        return operations.findByDistributorId(distributorId).stream().map(LaborOperationEntity::toDomain).toList();
    }

    @Override
    public Optional<LaborOperation> findOperation(UUID id) {
        return operations.findById(id).map(LaborOperationEntity::toDomain);
    }

    @Override
    public boolean operationCodeExists(UUID distributorId, String code) {
        return operations.existsByDistributorIdAndCode(distributorId, code);
    }

    @Override
    public void save(LaborOperation op) {
        LaborOperationEntity entity = operations.findById(op.id()).orElse(null);
        if (entity == null) {
            entity = LaborOperationEntity.newFrom(op);
        } else {
            if (entity.version() != op.version()) {
                throw new ConcurrencyConflictException("İşçilik operasyonu", op.code());
            }
            entity.apply(op);
        }
        operations.saveAndFlush(entity);
    }

    @Override
    public List<LaborRate> findRates(UUID distributorId) {
        return rates.findByDistributorId(distributorId).stream().map(LaborRateEntity::toDomain).toList();
    }

    @Override
    public void save(LaborRate rate) {
        rates.saveAndFlush(LaborRateEntity.from(rate));
    }
}
