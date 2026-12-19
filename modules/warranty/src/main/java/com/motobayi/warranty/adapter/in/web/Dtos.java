package com.motobayi.warranty.adapter.in.web;

import com.motobayi.shared.domain.Money;
import com.motobayi.warranty.application.WarrantyClaimService.ClaimView;
import com.motobayi.warranty.application.port.WarrantyClaimRepository.Summary;
import com.motobayi.warranty.domain.ClaimEvent;
import com.motobayi.warranty.domain.ClaimLine;
import com.motobayi.warranty.domain.ClaimStatus;
import com.motobayi.warranty.domain.WarrantyClaim;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

final class Dtos {

    private Dtos() {
    }

    private static BigDecimal amount(Money m) {
        return m == null ? null : m.amount();
    }

    private static BigDecimal gross(Money net, Money vat) {
        return net == null ? null : net.plus(vat).amount();
    }

    record ClaimSummaryDto(UUID id, String number, ClaimStatus status, UUID dealerId, String dealerName, UUID workOrderId,
                           String workOrderNumber, String vin, int lineCount, BigDecimal claimedGross, BigDecimal approvedGross,
                           LocalDate submitDeadline, Instant submittedAt, Instant createdAt) {
        static ClaimSummaryDto of(Summary s) {
            return new ClaimSummaryDto(s.id(), s.number(), s.status(), s.dealerId(), s.dealerName(), s.workOrderId(),
                    s.workOrderNumber(), s.vin(), s.lineCount(), amount(s.claimedGross()), amount(s.approvedGross()),
                    s.submitDeadline(), s.submittedAt(), s.createdAt());
        }
    }

    record ClaimLineDto(UUID id, UUID workOrderLineId, ClaimLine.Type type, String code, String name, BigDecimal quantity,
                        BigDecimal unitPrice, BigDecimal vatRate, BigDecimal claimedNet, boolean covered, String coverageReason,
                        LocalDate coverageExpiresOn, Integer coverageMaxKm, ClaimLine.Decision decision, BigDecimal approvedNet,
                        String decisionNote) {
        static ClaimLineDto of(ClaimLine l) {
            return new ClaimLineDto(l.id(), l.workOrderLineId(), l.type(), l.code(), l.name(), l.quantity(), l.unitPrice().amount(),
                    l.vatRate(), l.claimedNet().amount(), l.coverage().covered(), l.coverage().reason(), l.coverage().expiresOn(),
                    l.coverage().maxKm(), l.decision(), amount(l.approvedNet()), l.decisionNote());
        }
    }

    record ClaimEventDto(Instant at, String actorName, ClaimEvent.Action action, String note) {
        static ClaimEventDto of(ClaimEvent e) {
            return new ClaimEventDto(e.at(), e.actorName(), e.action(), e.note());
        }
    }

    record ClaimDto(UUID id, String number, ClaimStatus status, UUID workOrderId, String workOrderNumber, UUID dealerId,
                    String dealerName, UUID distributorId, String distributorName, UUID vehicleId, String vin, String modelName,
                    LocalDate warrantyStart, int km, String complaint, String diagnosis, Instant repairedAt, LocalDate submitDeadline,
                    boolean expired, Instant submittedAt, Instant decidedAt, BigDecimal claimedNet, BigDecimal claimedVat,
                    BigDecimal claimedGross, BigDecimal approvedNet, BigDecimal approvedVat, BigDecimal approvedGross,
                    List<ClaimLineDto> lines, List<ClaimEventDto> history, long version) {
        static ClaimDto of(ClaimView v) {
            WarrantyClaim c = v.claim();
            return new ClaimDto(c.id(), c.number(), c.status(), c.workOrderId(), c.workOrderNumber(), c.dealerId(), v.dealerName(),
                    c.distributorId(), v.distributorName(), c.vehicleId(), c.vin(), v.modelName(), c.warrantyStart(), c.km(),
                    c.complaint(), c.diagnosis(), c.repairedAt(), c.submitDeadline(), v.expired(), c.submittedAt(), c.decidedAt(),
                    amount(c.claimedNet()), amount(c.claimedVat()), gross(c.claimedNet(), c.claimedVat()),
                    amount(c.approvedNet()), amount(c.approvedVat()), gross(c.approvedNet(), c.approvedVat()),
                    c.lines().stream().map(ClaimLineDto::of).toList(), c.history().stream().map(ClaimEventDto::of).toList(),
                    c.version());
        }
    }

    record SubmitRequest(@NotNull Long version, @Size(max = 2000) String note) {
    }

    record TextRequest(@NotNull Long version, @Size(max = 2000) String text) {
    }

    record LineDecisionRequest(@NotNull UUID lineId, @NotNull ClaimLine.Decision decision, BigDecimal approvedAmount,
                               @Size(max = 1000) String note) {
    }

    record DecisionRequest(@NotNull Long version, @NotEmpty List<@Valid LineDecisionRequest> lines, @Size(max = 2000) String note) {
    }
}
