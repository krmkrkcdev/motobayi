package com.motobayi.inventory.application.port;

import com.motobayi.catalog.api.PartSummary;
import com.motobayi.inventory.domain.Transfer;

import java.util.Map;
import java.util.UUID;

/** Transfer olaylarının çıkış kapısı (outbox'a yazar; çağıranın transaction'ında). */
public interface TransferEventPublisher {

    void received(Transfer transfer, Map<UUID, PartSummary> parts);
}
