package com.motobayi.inventory.application.port;

import com.motobayi.inventory.domain.Warehouse;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WarehouseRepository {

    Optional<Warehouse> findById(UUID id);

    /** {@code organizationIdsOrNull == null}: hepsi. */
    List<Warehouse> findByOrganizations(Collection<UUID> organizationIdsOrNull);

    boolean codeExists(UUID organizationId, String code);

    void save(Warehouse warehouse);
}
