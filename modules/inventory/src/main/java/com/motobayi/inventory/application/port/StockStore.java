package com.motobayi.inventory.application.port;

import com.motobayi.inventory.domain.FifoLot;
import com.motobayi.inventory.domain.StockBalance;
import com.motobayi.inventory.domain.StockMovement;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bakiye, lot ve defter. Yazma işlemleri bir transaction içinde ve önce {@link #lock} çağrılarak yapılır. */
public interface StockStore {

    /**
     * Verilen depo+parça bakiye satırlarını (yoksa oluşturarak) {@code SELECT ... FOR UPDATE} ile kilitler.
     * Satırlar her zaman aynı sırada (depo, parça) kilitlenir: iki işlem aynı satırları ters sırada kilitlemeye
     * çalışıp birbirini sonsuza kadar beklemez (deadlock önlemi).
     */
    Map<Key, StockBalance> lock(Collection<Key> keys);

    void save(StockBalance balance);

    List<FifoLot> openLots(UUID warehouseId, UUID partId);

    void updateRemaining(Collection<FifoLot> lots);

    void insertLot(UUID warehouseId, UUID partId, FifoLot lot, String sourceType, UUID sourceId);

    void record(StockMovement movement);

    List<StockRow> stockOf(UUID warehouseId);

    /** Organizasyonun tüm depolarındaki toplam eldeki adet (minimum stok karşılaştırması için). */
    Map<UUID, Integer> onHandByPart(UUID organizationId);

    PageResult<StockMovement> movements(UUID warehouseId, UUID partIdOrNull, PageQuery page);

    record Key(UUID warehouseId, UUID partId) implements Comparable<Key> {
        @Override
        public int compareTo(Key o) {
            int c = warehouseId.compareTo(o.warehouseId);
            return c != 0 ? c : partId.compareTo(o.partId);
        }
    }

    /** @param value açık lotların FIFO değeri (kalan adet × birim maliyet) */
    record StockRow(UUID partId, int onHand, int reserved, Money value) {
    }
}
