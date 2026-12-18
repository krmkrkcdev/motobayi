package com.motobayi.inventory.api;

import java.util.UUID;

/**
 * İş emri modülünün (4. aşama) stokla konuştuğu arayüz.
 * <ul>
 *   <li>Parça iş emrine eklenince {@link #reserve}: adet başkasına verilemez ama depodan çıkmaz.</li>
 *   <li>İş emri tamamlanınca {@link #consume}: FIFO ile stoktan düşülür, maliyet döner.</li>
 *   <li>İptal ya da satır silinirse {@link #release}.</li>
 * </ul>
 * Kiracı kontrolü yapmaz; çağıran modül deponun kendi organizasyonuna ait olduğunu doğrular.
 */
public interface StockReservations {

    UUID reserve(UUID warehouseId, UUID partId, int quantity, String referenceType, UUID referenceId);

    void release(UUID reservationId);

    ConsumedStock consume(UUID reservationId, UUID userId, String referenceNo);
}
