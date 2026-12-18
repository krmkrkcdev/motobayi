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

    /**
     * {@link #reserve} gibi, ama kullanılabilir adet yetmezse exception yerine boş döner.
     *
     * <p>Neden ayrı bir metot? Çağıran (iş emri) kendi transaction'ı içindedir. {@code @Transactional} bir
     * metottan exception çıkarsa Spring ortak transaction'ı "yalnızca geri alınabilir" işaretler; exception
     * yakalansa bile iş emri kaydedilemez. "Stok yok" burada hata değil, beklenen bir sonuçtur.
     */
    java.util.Optional<UUID> tryReserve(UUID warehouseId, UUID partId, int quantity, String referenceType, UUID referenceId);

    /** Deponun sahibi olan organizasyon (iş emri, deponun kendi bayisine ait olduğunu doğrular). */
    java.util.Optional<UUID> warehouseOwner(UUID warehouseId);

    void release(UUID reservationId);

    ConsumedStock consume(UUID reservationId, UUID userId, String referenceNo);
}
