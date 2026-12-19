package com.motobayi.warranty.adapter.out.persistence;

import com.motobayi.warranty.domain.ClaimEvent;
import com.motobayi.warranty.domain.ClaimLine;
import com.motobayi.warranty.domain.ClaimStatus;
import com.motobayi.warranty.domain.WarrantyClaim;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Entity
@Table(name = "warranty_claim")
class WarrantyClaimEntity {

    @Id
    private UUID id;
    private String number;
    private UUID workOrderId;
    private String workOrderNumber;
    private UUID dealerId;
    private UUID distributorId;
    private UUID vehicleId;
    private String vin;
    private UUID modelId;
    private LocalDate warrantyStart;
    private int km;
    private String complaint;
    private String diagnosis;
    private Instant repairedAt;
    private LocalDate submitDeadline;
    @Enumerated(EnumType.STRING)
    private ClaimStatus status;
    private Instant submittedAt;
    private Instant decidedAt;
    private Instant createdAt;
    private Instant updatedAt;
    @Version
    private Long version;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "claim_id", nullable = false)
    @OrderBy("position")
    private List<ClaimLineEntity> lines = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL)
    @JoinColumn(name = "claim_id", nullable = false)
    @OrderBy("at")
    private List<ClaimEventEntity> history = new ArrayList<>();

    protected WarrantyClaimEntity() {
    }

    static WarrantyClaimEntity newFrom(WarrantyClaim c, Instant now) {
        WarrantyClaimEntity e = new WarrantyClaimEntity();
        e.id = c.id();
        e.number = c.number();
        e.workOrderId = c.workOrderId();
        e.workOrderNumber = c.workOrderNumber();
        e.dealerId = c.dealerId();
        e.distributorId = c.distributorId();
        e.vehicleId = c.vehicleId();
        e.vin = c.vin();
        e.modelId = c.modelId();
        e.warrantyStart = c.warrantyStart();
        e.km = c.km();
        e.complaint = c.complaint();
        e.diagnosis = c.diagnosis();
        e.repairedAt = c.repairedAt();
        e.submitDeadline = c.submitDeadline();
        e.createdAt = c.createdAt();
        List<ClaimLine> domainLines = c.lines();
        for (int i = 0; i < domainLines.size(); i++) {
            e.lines.add(ClaimLineEntity.newFrom(domainLines.get(i), i + 1));
        }
        e.apply(c, now);
        return e;
    }

    /** Durum, tarihler, satır kararları ve yeni geçmiş kayıtları. updatedAt her kayıtta değişir: sürüm de artar. */
    void apply(WarrantyClaim c, Instant now) {
        status = c.status();
        submittedAt = c.submittedAt();
        decidedAt = c.decidedAt();
        updatedAt = now;
        Map<UUID, ClaimLine> byId = c.lines().stream().collect(Collectors.toMap(ClaimLine::id, Function.identity()));
        lines.forEach(l -> l.applyDecision(byId.get(l.id())));
        Set<UUID> known = history.stream().map(ClaimEventEntity::id).collect(Collectors.toSet());
        for (ClaimEvent event : c.history()) {
            if (!known.contains(event.id())) {
                history.add(ClaimEventEntity.newFrom(event));
            }
        }
    }

    long version() {
        return version == null ? 0 : version;
    }

    WarrantyClaim toDomain() {
        return new WarrantyClaim(id, number, workOrderId, workOrderNumber, dealerId, distributorId, vehicleId, vin, modelId,
                warrantyStart, km, complaint, diagnosis, repairedAt, submitDeadline, status,
                lines.stream().map(ClaimLineEntity::toDomain).toList(), history.stream().map(ClaimEventEntity::toDomain).toList(),
                submittedAt, decidedAt, createdAt, version());
    }
}
