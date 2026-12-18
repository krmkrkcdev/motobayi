package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.Money;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FifoTest {

    final Instant t0 = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void consumesOldestLotFirstAndSpillsIntoNext() {
        FifoLot old = FifoLot.receive(t0, Money.tl("100"), 10);
        FifoLot newer = FifoLot.receive(t0.plusSeconds(60), Money.tl("120"), 10);

        // Liste sırası ters verilse de tarih sırasına göre tüketilir.
        List<CostLayer> layers = Fifo.consume(List.of(newer, old), 15);

        assertThat(layers).extracting(CostLayer::quantity).containsExactly(10, 5);
        assertThat(CostLayer.total(layers, Money.tl("0"))).isEqualTo(Money.tl("1600"));
        assertThat(old.remaining()).isZero();
        assertThat(newer.remaining()).isEqualTo(5);
    }

    @Test
    void exactQuantityLeavesNoEmptyLayers() {
        FifoLot lot = FifoLot.receive(t0, Money.tl("50"), 3);
        assertThat(Fifo.consume(List.of(lot), 3)).hasSize(1);
    }

    @Test
    void notEnoughInLotsIsAnInternalInconsistency() {
        FifoLot lot = FifoLot.receive(t0, Money.tl("50"), 3);
        assertThatThrownBy(() -> Fifo.consume(List.of(lot), 4)).isInstanceOf(IllegalStateException.class);
    }
}
