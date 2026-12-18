package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.DomainException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Bir iş emri satırı için ayrılmış stok. Akış: ACTIVE → CONSUMED (iş emri tamamlandı, stoktan düşüldü)
 * ya da ACTIVE → RELEASED (iş emri iptal ya da satır silindi, adet tekrar kullanılabilir).
 */
public class Reservation {

    public enum Status { ACTIVE, CONSUMED, RELEASED }

    private final UUID id;
    private final UUID warehouseId;
    private final UUID partId;
    private final int quantity;
    private final String referenceType;
    private final UUID referenceId;
    private Status status;
    private final Instant createdAt;

    public Reservation(UUID id, UUID warehouseId, UUID partId, int quantity, String referenceType, UUID referenceId,
                       Status status, Instant createdAt) {
        this.id = Objects.requireNonNull(id);
        this.warehouseId = warehouseId;
        this.partId = partId;
        this.quantity = quantity;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.status = status;
        this.createdAt = createdAt;
    }

    public static Reservation create(UUID warehouseId, UUID partId, int quantity, String referenceType, UUID referenceId, Instant now) {
        StockBalance.requirePositive(quantity);
        return new Reservation(UUID.randomUUID(), warehouseId, partId, quantity, referenceType, referenceId, Status.ACTIVE, now);
    }

    public void consume() {
        requireActive();
        status = Status.CONSUMED;
    }

    public void release() {
        requireActive();
        status = Status.RELEASED;
    }

    private void requireActive() {
        if (status != Status.ACTIVE) {
            throw new DomainException("reservation.not-active", "Rezervasyon aktif değil (durum: " + status + ")");
        }
    }

    public UUID id() { return id; }
    public UUID warehouseId() { return warehouseId; }
    public UUID partId() { return partId; }
    public int quantity() { return quantity; }
    public String referenceType() { return referenceType; }
    public UUID referenceId() { return referenceId; }
    public Status status() { return status; }
    public Instant createdAt() { return createdAt; }
}
