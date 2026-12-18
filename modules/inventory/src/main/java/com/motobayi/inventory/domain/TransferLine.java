package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.Money;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Transfer satırı.
 *
 * @param unitPrice organizasyonlar arası transferde satış fiyatı (alıcının maliyeti olur ve faturaya yansır);
 *                  aynı organizasyon içinde null (maliyet lotlarla aynen taşınır)
 * @param layers    gönderen depoda FIFO ile tüketilen lotlar (sevkte dolar; iptalde aynı maliyetle geri girer)
 */
public record TransferLine(int lineNo, UUID partId, int quantity, Money unitPrice, List<CostLayer> layers) {

    public TransferLine {
        Objects.requireNonNull(partId);
        StockBalance.requirePositive(quantity);
        layers = layers == null ? List.of() : List.copyOf(layers);
    }

    public TransferLine withLayers(List<CostLayer> consumed) {
        return new TransferLine(lineNo, partId, quantity, unitPrice, consumed);
    }
}
