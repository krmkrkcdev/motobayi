package com.motobayi.inventory.api;

import com.motobayi.shared.domain.Money;

import java.util.UUID;

/** Rezervasyonun stoktan düşülmesinin sonucu: FIFO ile hesaplanan toplam maliyet (iş emri karlılığı için). */
public record ConsumedStock(UUID reservationId, int quantity, Money totalCost) {
}
