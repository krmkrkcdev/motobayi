package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.DomainException;

import java.util.Objects;
import java.util.UUID;

/**
 * Bir depodaki bir parçanın bakiyesi.
 *
 * <ul>
 *   <li>{@code onHand}: fiziksel olarak depoda olan adet.</li>
 *   <li>{@code reserved}: bir iş emrine ayrılmış ama henüz düşülmemiş adet.</li>
 *   <li>{@code available = onHand - reserved}: yeni bir iş emrine ya da transfere verilebilecek adet.</li>
 * </ul>
 * Değişmez kural: {@code 0 <= reserved <= onHand}. Her işlem bu kuralı korur ya da hata verir.
 */
public class StockBalance {

    private final UUID warehouseId;
    private final UUID partId;
    private int onHand;
    private int reserved;

    public StockBalance(UUID warehouseId, UUID partId, int onHand, int reserved) {
        this.warehouseId = Objects.requireNonNull(warehouseId);
        this.partId = Objects.requireNonNull(partId);
        if (onHand < 0 || reserved < 0 || reserved > onHand) {
            throw new IllegalStateException("Geçersiz bakiye: onHand=%d reserved=%d".formatted(onHand, reserved));
        }
        this.onHand = onHand;
        this.reserved = reserved;
    }

    public int available() {
        return onHand - reserved;
    }

    public void receive(int quantity) {
        requirePositive(quantity);
        onHand += quantity;
    }

    public void reserve(int quantity) {
        requirePositive(quantity);
        requireAvailable(quantity);
        reserved += quantity;
    }

    public void releaseReservation(int quantity) {
        requirePositive(quantity);
        if (quantity > reserved) {
            throw new IllegalStateException("Rezerve olandan fazla serbest bırakılamaz");
        }
        reserved -= quantity;
    }

    /** Rezerve edilmemiş stoktan çıkış (ör. transfer). */
    public void issue(int quantity) {
        requirePositive(quantity);
        requireAvailable(quantity);
        onHand -= quantity;
    }

    /** Daha önce rezerve edilmiş adedin stoktan düşülmesi (ör. iş emri tamamlandı). */
    public void issueReserved(int quantity) {
        requirePositive(quantity);
        if (quantity > reserved) {
            throw new IllegalStateException("Rezerve olandan fazla düşülemez");
        }
        reserved -= quantity;
        onHand -= quantity;
    }

    private void requireAvailable(int quantity) {
        if (quantity > available()) {
            throw new DomainException("inventory.insufficient-stock",
                    "Yetersiz stok: istenen %d, kullanılabilir %d".formatted(quantity, available()));
        }
    }

    static void requirePositive(int quantity) {
        if (quantity <= 0) {
            throw new DomainException("inventory.invalid-quantity", "Adet 0'dan büyük olmalı");
        }
    }

    public UUID warehouseId() { return warehouseId; }
    public UUID partId() { return partId; }
    public int onHand() { return onHand; }
    public int reserved() { return reserved; }
}
