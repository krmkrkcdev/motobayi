package com.motobayi.inventory.application.port;

import java.util.List;
import java.util.UUID;

public interface MinimumStockRepository {

    void upsert(UUID dealerId, UUID partId, UUID distributorId, int quantity);

    void delete(UUID dealerId, UUID partId);

    List<MinimumStock> findByDealer(UUID dealerId);

    record MinimumStock(UUID dealerId, UUID partId, UUID distributorId, int quantity) {
    }
}
