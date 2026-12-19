package com.motobayi.warranty.adapter.out.persistence;

import com.motobayi.shared.domain.Money;
import com.motobayi.warranty.domain.ClaimLine;
import com.motobayi.warranty.domain.Coverage;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "warranty_claim_line")
class ClaimLineEntity {

    @Id
    private UUID id;
    private int position;
    private UUID workOrderLineId;
    @Enumerated(EnumType.STRING)
    private ClaimLine.Type type;
    private String code;
    private String name;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private BigDecimal vatRate;
    private UUID partGroupId;
    private boolean covered;
    private String coverageReason;
    private LocalDate coverageExpiresOn;
    private Integer coverageMaxKm;
    @Enumerated(EnumType.STRING)
    private ClaimLine.Decision decision;
    private BigDecimal approvedNet;
    private String decisionNote;

    protected ClaimLineEntity() {
    }

    static ClaimLineEntity newFrom(ClaimLine l, int position) {
        ClaimLineEntity e = new ClaimLineEntity();
        e.id = l.id();
        e.position = position;
        e.workOrderLineId = l.workOrderLineId();
        e.type = l.type();
        e.code = l.code();
        e.name = l.name();
        e.quantity = l.quantity();
        e.unitPrice = l.unitPrice().amount();
        e.vatRate = l.vatRate();
        e.partGroupId = l.partGroupId();
        e.covered = l.coverage().covered();
        e.coverageReason = l.coverage().reason();
        e.coverageExpiresOn = l.coverage().expiresOn();
        e.coverageMaxKm = l.coverage().maxKm();
        e.applyDecision(l);
        return e;
    }

    /** Oluştuktan sonra satırda değişen tek şey karardır. */
    void applyDecision(ClaimLine l) {
        decision = l.decision();
        approvedNet = l.approvedNet() == null ? null : l.approvedNet().amount();
        decisionNote = l.decisionNote();
    }

    UUID id() {
        return id;
    }

    ClaimLine toDomain() {
        return new ClaimLine(id, workOrderLineId, type, code, name, quantity, Money.of(unitPrice, Money.TRY), vatRate, partGroupId,
                new Coverage(covered, coverageReason, coverageExpiresOn, coverageMaxKm), decision,
                approvedNet == null ? null : Money.of(approvedNet, Money.TRY), decisionNote);
    }
}
