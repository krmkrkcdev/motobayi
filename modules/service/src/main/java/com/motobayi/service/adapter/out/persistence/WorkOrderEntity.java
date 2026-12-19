package com.motobayi.service.adapter.out.persistence;

import com.motobayi.service.domain.DistributorReview;
import com.motobayi.service.domain.PhotoPolicy;
import com.motobayi.service.domain.ServiceRules;
import com.motobayi.service.domain.WorkOrder;
import com.motobayi.service.domain.WorkOrderLine;
import com.motobayi.service.domain.WorkOrderStatus;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "work_order")
class WorkOrderEntity {

    @Id
    private UUID id;
    private String number;
    private UUID dealerId;
    private UUID distributorId;
    private UUID vehicleId;
    private UUID customerId;
    private UUID warehouseId;
    private int km;
    private String complaint;
    private boolean preApprovalRequired;
    @Enumerated(EnumType.STRING)
    private PhotoPolicy photoPolicy;
    private String diagnosis;
    @Enumerated(EnumType.STRING)
    private WorkOrderStatus status;
    /** Distribütörün son kararı; null = karar yok. */
    private Boolean distributorApproved;
    private UUID distributorReviewerId;
    private String distributorReviewerName;
    private String distributorReviewNote;
    private Instant distributorReviewedAt;
    private String customerApprovedBy;
    private Instant customerApprovedAt;
    private String cancelReason;
    private Instant createdAt;
    private UUID createdBy;
    private Instant closedAt;
    /**
     * Her kayıtta güncellenir. Yalnızca bir satır değişse bile (ör. rezervasyon) iş emrinin kendisi "kirli" olur
     * ve {@code @Version} artar; böylece satır değişiklikleri de eşzamanlılık kontrolüne girer.
     */
    private Instant updatedAt;
    @Version
    private Long version;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "work_order_id", nullable = false)
    @OrderBy("position")
    private List<WorkOrderLineEntity> lines = new ArrayList<>();

    protected WorkOrderEntity() {
    }

    static WorkOrderEntity newFrom(WorkOrder w, Instant now) {
        WorkOrderEntity e = new WorkOrderEntity();
        e.id = w.id();
        e.number = w.number();
        e.dealerId = w.dealerId();
        e.distributorId = w.distributorId();
        e.vehicleId = w.vehicleId();
        e.customerId = w.customerId();
        e.warehouseId = w.warehouseId();
        e.km = w.km();
        e.complaint = w.complaint();
        e.preApprovalRequired = w.rules().preApprovalRequired();
        e.photoPolicy = w.rules().photoPolicy();
        e.createdAt = w.createdAt();
        e.createdBy = w.createdBy();
        e.apply(w, now);
        return e;
    }

    void apply(WorkOrder w, Instant now) {
        diagnosis = w.diagnosis();
        status = w.status();
        DistributorReview r = w.distributorReview();
        distributorApproved = r == null ? null : r.approved();
        distributorReviewerId = r == null ? null : r.reviewerId();
        distributorReviewerName = r == null ? null : r.reviewerName();
        distributorReviewNote = r == null ? null : r.note();
        distributorReviewedAt = r == null ? null : r.at();
        customerApprovedBy = w.customerApprovedBy();
        customerApprovedAt = w.customerApprovedAt();
        cancelReason = w.cancelReason();
        closedAt = w.closedAt();
        updatedAt = now;
        syncLines(w.lines());
    }

    /** Domain satırlarını entity listesiyle eşler: silineni kaldırır, var olanı günceller, yeniyi ekler. */
    private void syncLines(List<WorkOrderLine> domainLines) {
        Map<UUID, WorkOrderLineEntity> existing = new HashMap<>();
        lines.forEach(l -> existing.put(l.id(), l));
        List<WorkOrderLineEntity> result = new ArrayList<>();
        for (int i = 0; i < domainLines.size(); i++) {
            WorkOrderLine l = domainLines.get(i);
            WorkOrderLineEntity entity = existing.get(l.id());
            if (entity == null) {
                entity = WorkOrderLineEntity.newFrom(l, i + 1);
            } else {
                entity.apply(l, i + 1);
            }
            result.add(entity);
        }
        lines.clear();
        lines.addAll(result);
    }

    long version() {
        return version == null ? 0 : version;
    }

    WorkOrder toDomain() {
        DistributorReview review = distributorApproved == null ? null
                : new DistributorReview(distributorApproved, distributorReviewerId, distributorReviewerName, distributorReviewNote,
                distributorReviewedAt);
        return new WorkOrder(id, number, dealerId, distributorId, vehicleId, customerId, warehouseId, km, complaint,
                new ServiceRules(preApprovalRequired, photoPolicy), diagnosis, status,
                lines.stream().map(WorkOrderLineEntity::toDomain).toList(), review, customerApprovedBy, customerApprovedAt,
                cancelReason, createdAt, createdBy, closedAt, version());
    }
}
