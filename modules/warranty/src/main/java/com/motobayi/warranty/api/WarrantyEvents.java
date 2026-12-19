package com.motobayi.warranty.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Garanti modülünün yayınladığı olayların sözleşmesi. */
public final class WarrantyEvents {

    public static final String DECIDED_TOPIC = "motobayi.warranty.claim-decided";
    public static final String DECIDED_TYPE = "WarrantyClaimDecided";

    private WarrantyEvents() {
    }

    /**
     * Distribütör karar verdi. Onaylanan tutar (KDV hariç ve KDV) için bayi distribütöre fatura keser;
     * 6. aşamada muhasebe modülü bu olaydan faturayı hazırlar.
     *
     * @param status APPROVED, PARTIALLY_APPROVED ya da REJECTED
     */
    public record Decided(int schemaVersion, UUID claimId, String number, UUID workOrderId, String workOrderNumber,
                          UUID dealerId, UUID distributorId, String status, Instant decidedAt,
                          BigDecimal approvedNet, BigDecimal approvedVat, List<Line> lines) {
    }

    /** @param decision APPROVED, PARTIAL ya da REJECTED */
    public record Line(UUID claimLineId, UUID workOrderLineId, String type, String code, String name, String decision,
                       BigDecimal claimedNet, BigDecimal approvedNet, BigDecimal vatRate) {
    }
}
