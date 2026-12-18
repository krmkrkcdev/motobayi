package com.motobayi.catalog.application.port;

import com.motobayi.catalog.domain.DistributorPolicy;

import java.util.Optional;
import java.util.UUID;

public interface PolicyRepository {

    Optional<DistributorPolicy> find(UUID distributorId);

    void save(DistributorPolicy policy);
}
