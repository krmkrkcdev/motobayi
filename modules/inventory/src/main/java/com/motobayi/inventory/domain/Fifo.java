package com.motobayi.inventory.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** FIFO tüketimi: en eski lottan başlayarak istenen adedi karşılar ve hangi lottan ne kadar alındığını döner. */
public final class Fifo {

    public static List<CostLayer> consume(List<FifoLot> lots, int quantity) {
        StockBalance.requirePositive(quantity);
        int open = lots.stream().mapToInt(FifoLot::remaining).sum();
        if (open < quantity) {
            // Bakiye ile lotlar tutarsız demektir; bu bir programlama/veri hatasıdır, kullanıcı hatası değil.
            throw new IllegalStateException("Lotlarda yeterli adet yok: %d < %d".formatted(open, quantity));
        }
        List<FifoLot> ordered = lots.stream()
                .filter(l -> l.remaining() > 0)
                .sorted(Comparator.comparing(FifoLot::receivedAt).thenComparing(l -> l.id().toString()))
                .toList();
        List<CostLayer> layers = new ArrayList<>();
        int left = quantity;
        for (FifoLot lot : ordered) {
            if (left == 0) {
                break;
            }
            int taken = lot.take(left);
            layers.add(new CostLayer(lot.id(), taken, lot.unitCost()));
            left -= taken;
        }
        return layers;
    }

    private Fifo() {
    }
}
