package com.motobayi.service.application.port;

import com.motobayi.service.domain.WorkOrder;
import com.motobayi.service.domain.WorkOrderLine;
import com.motobayi.service.domain.WorkOrderStatus;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkOrderRepository {

    long nextNumber();

    Optional<WorkOrder> findById(UUID id);

    /** Ekler ya da günceller; sürüm tutmazsa {@code ConcurrencyConflictException}. */
    WorkOrder save(WorkOrder workOrder);

    /**
     * Aracın kapanmış (tamamlanmış ya da teslim edilmiş) iş emirleri, yeniden eskiye. Fiyat ve müşteri bilgisi taşımaz:
     * başka bayilerin de göreceği bir özettir.
     */
    List<HistoryEntry> history(UUID vehicleId);

    record HistoryEntry(UUID workOrderId, String number, UUID dealerId, Instant createdAt, Instant closedAt, int km,
                        String complaint, List<HistoryLine> lines) {
    }

    record HistoryLine(WorkOrderLine.Type type, String code, String name, BigDecimal quantity, boolean warranty) {
    }

    /** Liste ekranı için okuma modeli (araç, müşteri adı ve toplam tek sorguda). */
    PageResult<Summary> search(Query query, PageQuery page);

    /**
     * @param dealerIdsOrNull       null: tüm bayiler
     * @param distributorIdOrNull   distribütör kullanıcısı için yalnızca kendi markaları
     * @param text                  iş emri no, şasi no ya da plakada geçen metin
     */
    record Query(Collection<UUID> dealerIdsOrNull, UUID distributorIdOrNull, Collection<WorkOrderStatus> statuses, String text) {
    }

    /** {@code dealerName} depodan boş gelir; servis katmanı kimlik modülünden doldurur. */
    record Summary(UUID id, String number, WorkOrderStatus status, UUID dealerId, String dealerName, UUID vehicleId, String vin,
                   String plate, UUID modelId, String customerName, int km, Money grossTotal, Instant createdAt) {

        public Summary with(String dealerName, String customerName) {
            return new Summary(id, number, status, dealerId, dealerName, vehicleId, vin, plate, modelId, customerName, km,
                    grossTotal, createdAt);
        }
    }
}
