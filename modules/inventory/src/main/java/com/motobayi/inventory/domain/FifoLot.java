package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.Money;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Maliyet lotu: aynı anda, aynı birim maliyetle depoya giren parti. FIFO'da en eski lot önce tüketilir.
 * Ör. 10 adet 100 TL'den, sonra 10 adet 120 TL'den girdiyse 15 adetlik çıkışın maliyeti 10×100 + 5×120'dir.
 */
public class FifoLot {

    private final UUID id;
    private final Instant receivedAt;
    private final Money unitCost;
    private int remaining;

    public FifoLot(UUID id, Instant receivedAt, Money unitCost, int remaining) {
        this.id = Objects.requireNonNull(id);
        this.receivedAt = Objects.requireNonNull(receivedAt);
        this.unitCost = Objects.requireNonNull(unitCost);
        this.remaining = remaining;
    }

    public static FifoLot receive(Instant at, Money unitCost, int quantity) {
        StockBalance.requirePositive(quantity);
        return new FifoLot(UUID.randomUUID(), at, unitCost, quantity);
    }

    int take(int wanted) {
        int taken = Math.min(wanted, remaining);
        remaining -= taken;
        return taken;
    }

    public UUID id() { return id; }
    public Instant receivedAt() { return receivedAt; }
    public Money unitCost() { return unitCost; }
    public int remaining() { return remaining; }
}
