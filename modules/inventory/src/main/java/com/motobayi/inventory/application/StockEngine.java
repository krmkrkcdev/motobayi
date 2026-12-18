package com.motobayi.inventory.application;

import com.motobayi.inventory.application.port.StockStore;
import com.motobayi.inventory.application.port.StockStore.Key;
import com.motobayi.inventory.domain.CostLayer;
import com.motobayi.inventory.domain.Fifo;
import com.motobayi.inventory.domain.FifoLot;
import com.motobayi.inventory.domain.MovementType;
import com.motobayi.inventory.domain.StockBalance;
import com.motobayi.inventory.domain.StockMovement;
import com.motobayi.shared.domain.Money;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tüm stok değişikliklerinin geçtiği tek yer: bakiye + FIFO lotları + defter kaydı birlikte güncellenir.
 *
 * <p>Kullanım: önce {@link #lock} ile etkilenen bakiye satırları kilitlenir, sonra giriş/çıkış yapılır.
 * Kilit transaction sonunda bırakılır. Böylece aynı parçanın son adedini iki kişi aynı anda alamaz:
 * ikinci işlem, birincisi bitene kadar bekler ve güncel bakiyeyi görür.
 *
 * <p>{@code MANDATORY}: bu sınıf kendi transaction'ını açmaz; çağıran servis transaction içinde olmalıdır.
 * Kilit ile değişiklik aynı transaction'da olmazsa kilit anlamsızdır.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class StockEngine {

    /** Hareketin kaynağı (defterde görünür): ör. TRANSFER + transfer ID + "TR-2026-000012". */
    record Ref(String type, UUID id, String number, UUID userId) {
    }

    private final StockStore store;
    private final Clock clock;

    StockEngine(StockStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    Map<Key, StockBalance> lock(Collection<Key> keys) {
        return store.lock(keys);
    }

    Instant now() {
        return clock.instant();
    }

    void receive(StockBalance balance, int quantity, Money unitCost, MovementType type, Ref ref) {
        FifoLot lot = FifoLot.receive(now(), unitCost, quantity);
        balance.receive(quantity);
        store.save(balance);
        store.insertLot(balance.warehouseId(), balance.partId(), lot, ref.type(), ref.id());
        record(balance, type, quantity, unitCost.times(java.math.BigDecimal.valueOf(quantity)), ref);
    }

    /** Lot maliyetleri korunarak giriş (şirket içi transfer, iptal edilen sevkiyatın geri dönüşü). */
    void receiveLayers(StockBalance balance, List<CostLayer> layers, MovementType type, Ref ref) {
        int quantity = 0;
        for (CostLayer layer : layers) {
            FifoLot lot = FifoLot.receive(now(), layer.unitCost(), layer.quantity());
            store.insertLot(balance.warehouseId(), balance.partId(), lot, ref.type(), ref.id());
            quantity += layer.quantity();
        }
        balance.receive(quantity);
        store.save(balance);
        record(balance, type, quantity, CostLayer.total(layers, Money.zero(Money.TRY)), ref);
    }

    /** Çıkış: kullanılabilir (ya da {@code fromReservation} ise rezerve) adetten düşer, FIFO maliyetini döner. */
    List<CostLayer> issue(StockBalance balance, int quantity, boolean fromReservation, MovementType type, Ref ref) {
        if (fromReservation) {
            balance.issueReserved(quantity);
        } else {
            balance.issue(quantity);
        }
        List<FifoLot> lots = store.openLots(balance.warehouseId(), balance.partId());
        List<CostLayer> layers = Fifo.consume(lots, quantity);
        store.updateRemaining(lots);
        store.save(balance);
        record(balance, type, quantity, CostLayer.total(layers, Money.zero(Money.TRY)), ref);
        return layers;
    }

    void save(StockBalance balance) {
        store.save(balance);
    }

    private void record(StockBalance b, MovementType type, int quantity, Money totalCost, Ref ref) {
        store.record(new StockMovement(UUID.randomUUID(), b.warehouseId(), b.partId(), type, quantity, totalCost, now(),
                ref.type(), ref.id(), ref.number(), ref.userId()));
    }
}
