package com.motobayi.service.domain;

import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

/**
 * İş emri satırı: işçilik ya da parça. Fiyatlar satır eklenirken katalogdan <b>kopyalanır</b> (snapshot):
 * katalogda fiyat sonradan değişse de açık iş emrinin tutarı değişmez.
 *
 * @param itemId         işçilikte operasyon, parçada parça ID'si
 * @param quantity       işçilikte saat (ör. 0.93), parçada adet
 * @param unitPrice      işçilikte saat ücreti, parçada liste fiyatı (KDV hariç)
 * @param vatRate        satırın KDV oranı (%)
 * @param reservationId  parça satırında stok rezervasyonu; null ise stok yetmedi ("parça bekliyor")
 * @param cost           tamamlanınca FIFO ile düşülen parçanın maliyeti (karlılık için); yalnızca bayi görür
 */
public record WorkOrderLine(UUID id, Type type, UUID itemId, String code, String name, BigDecimal quantity,
                            Money unitPrice, BigDecimal vatRate, Payer payer, UUID partGroupId, UUID reservationId, Money cost) {

    public enum Type { LABOR, PART }

    public WorkOrderLine {
        Objects.requireNonNull(id);
        Objects.requireNonNull(type);
        Objects.requireNonNull(payer);
    }

    public static WorkOrderLine labor(UUID operationId, String code, String name, BigDecimal hours, Money hourlyRate,
                                      BigDecimal vatRate, Payer payer) {
        return new WorkOrderLine(UUID.randomUUID(), Type.LABOR, operationId, code, name, hours, hourlyRate, vatRate, payer, null, null, null);
    }

    public static WorkOrderLine part(UUID partId, String code, String name, int quantity, Money unitPrice, BigDecimal vatRate,
                                     Payer payer, UUID partGroupId) {
        return new WorkOrderLine(UUID.randomUUID(), Type.PART, partId, code, name, BigDecimal.valueOf(quantity), unitPrice,
                vatRate, payer, partGroupId, null, null);
    }

    /** KDV hariç tutar, kuruşa yuvarlanmış. */
    public Money net() {
        return Money.of(unitPrice.amount().multiply(quantity).setScale(2, RoundingMode.HALF_UP), unitPrice.currency());
    }

    public Money vat() {
        return Money.of(net().amount().multiply(vatRate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP), unitPrice.currency());
    }

    public int partQuantity() {
        return quantity.intValueExact();
    }

    public boolean awaitingStock() {
        return type == Type.PART && reservationId == null;
    }

    public WorkOrderLine reserved(UUID newReservationId) {
        return new WorkOrderLine(id, type, itemId, code, name, quantity, unitPrice, vatRate, payer, partGroupId, newReservationId, cost);
    }

    public WorkOrderLine consumed(Money fifoCost) {
        return new WorkOrderLine(id, type, itemId, code, name, quantity, unitPrice, vatRate, payer, partGroupId, reservationId, fifoCost);
    }
}
