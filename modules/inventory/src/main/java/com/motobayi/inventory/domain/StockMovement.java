package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.Money;

import java.time.Instant;
import java.util.UUID;

/** Stok defteri kaydı. {@code totalCost}: girişte giren lotların, çıkışta FIFO ile tüketilen lotların toplam maliyeti. */
public record StockMovement(UUID id, UUID warehouseId, UUID partId, MovementType type, int quantity, Money totalCost,
                            Instant occurredAt, String referenceType, UUID referenceId, String referenceNo, UUID userId) {
}
