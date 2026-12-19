package com.motobayi.service.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Service modülünün yayınladığı olayların sözleşmesi. Tüketiciler (garanti, ileride muhasebe) bu alanlara güvenebilir;
 * alan eklemek geriye uyumludur, alan çıkarmak ya da anlamını değiştirmek {@code schemaVersion} artışı gerektirir.
 */
public final class WorkOrderEvents {

    public static final String COMPLETED_TOPIC = "motobayi.service.work-order-completed";
    public static final String COMPLETED_TYPE = "WorkOrderCompleted";

    private WorkOrderEvents() {
    }

    /**
     * İş emri tamamlandı: iş bitti, parçalar stoktan düştü. Olay, tüketicinin service'e geri sormasına gerek kalmayacak
     * kadar veri taşır ("event-carried state transfer"). Müşterinin kişisel verisi taşınmaz, yalnızca kimliği.
     */
    public record Completed(int schemaVersion, UUID workOrderId, String number, UUID dealerId, UUID distributorId,
                            UUID customerId, UUID vehicleId, String vin, UUID modelId, LocalDate warrantyStart, int km,
                            String complaint, String diagnosis, Instant completedAt, List<Line> lines) {
    }

    /**
     * @param payer CUSTOMER, WARRANTY ya da DEALER
     * @param type  LABOR ya da PART
     * @param cost  parçanın FIFO maliyeti (işçilikte null)
     */
    public record Line(UUID lineId, String type, UUID itemId, String code, String name, BigDecimal quantity,
                       BigDecimal unitPrice, BigDecimal vatRate, String payer, UUID partGroupId, BigDecimal cost) {
    }
}
