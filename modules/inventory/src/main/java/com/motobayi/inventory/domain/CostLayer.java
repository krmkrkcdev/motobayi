package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.Money;

import java.util.List;
import java.util.UUID;

/** Bir çıkışta tüketilen lot parçası: hangi lottan, kaç adet, hangi birim maliyetle. */
public record CostLayer(UUID lotId, int quantity, Money unitCost) {

    public Money total() {
        return unitCost.times(java.math.BigDecimal.valueOf(quantity));
    }

    public static Money total(List<CostLayer> layers, Money zero) {
        return layers.stream().map(CostLayer::total).reduce(zero, Money::plus);
    }
}
