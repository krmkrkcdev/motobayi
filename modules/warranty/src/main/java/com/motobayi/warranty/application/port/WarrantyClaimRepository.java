package com.motobayi.warranty.application.port;

import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import com.motobayi.warranty.domain.ClaimStatus;
import com.motobayi.warranty.domain.WarrantyClaim;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface WarrantyClaimRepository {

    long nextNumber();

    Optional<WarrantyClaim> findById(UUID id);

    boolean existsForWorkOrder(UUID workOrderId);

    WarrantyClaim save(WarrantyClaim claim);

    PageResult<Summary> search(Query query, PageQuery page);

    /**
     * @param dealerIdsOrNull     görülebilecek bayiler (null: hepsi, platform)
     * @param distributorIdOrNull yalnızca bu distribütörün başvuruları
     * @param text                başvuru no, iş emri no ya da şasi no içinde geçen
     */
    record Query(Collection<UUID> dealerIdsOrNull, UUID distributorIdOrNull, Collection<ClaimStatus> statuses, String text,
                 UUID workOrderIdOrNull) {
    }

    /** Liste satırı. Tutarlar KDV dahil; karar verilmediyse onaylanan null. */
    record Summary(UUID id, String number, ClaimStatus status, UUID dealerId, String dealerName, UUID workOrderId,
                   String workOrderNumber, String vin, UUID modelId, int lineCount, Money claimedGross, Money approvedGross,
                   LocalDate submitDeadline, Instant submittedAt, Instant createdAt) {

        public Summary withDealerName(String name) {
            return new Summary(id, number, status, dealerId, name, workOrderId, workOrderNumber, vin, modelId, lineCount,
                    claimedGross, approvedGross, submitDeadline, submittedAt, createdAt);
        }
    }
}
