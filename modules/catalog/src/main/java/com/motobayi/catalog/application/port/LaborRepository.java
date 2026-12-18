package com.motobayi.catalog.application.port;

import com.motobayi.catalog.domain.LaborOperation;
import com.motobayi.catalog.domain.LaborRate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LaborRepository {

    List<LaborOperation> findOperations(UUID distributorId);

    Optional<LaborOperation> findOperation(UUID id);

    boolean operationCodeExists(UUID distributorId, String code);

    void save(LaborOperation operation);

    List<LaborRate> findRates(UUID distributorId);

    void save(LaborRate rate);
}
