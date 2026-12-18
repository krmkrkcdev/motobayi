package com.motobayi.service.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * İş emri (aggregate). Satırlar ve durum yalnızca bu sınıfın metotlarıyla değişir; her metot önce kuralı kontrol eder.
 * Stok, katalog gibi dış işleri uygulama servisi yapar; bu sınıf yalnızca "şu durumda bu yapılabilir mi?" sorusunu cevaplar.
 */
public class WorkOrder {

    private final UUID id;
    private final String number;
    private final UUID dealerId;
    private final UUID distributorId;
    private final UUID vehicleId;
    private final UUID customerId;
    private final UUID warehouseId;
    private final int km;
    private final String complaint;
    private String diagnosis;
    private WorkOrderStatus status;
    private final List<WorkOrderLine> lines;
    private String customerApprovedBy;
    private Instant customerApprovedAt;
    private String cancelReason;
    private final Instant createdAt;
    private final UUID createdBy;
    private Instant closedAt;
    private final long version;

    public WorkOrder(UUID id, String number, UUID dealerId, UUID distributorId, UUID vehicleId, UUID customerId,
                     UUID warehouseId, int km, String complaint, String diagnosis, WorkOrderStatus status,
                     List<WorkOrderLine> lines, String customerApprovedBy, Instant customerApprovedAt, String cancelReason,
                     Instant createdAt, UUID createdBy, Instant closedAt, long version) {
        this.id = Objects.requireNonNull(id);
        this.number = number;
        this.dealerId = dealerId;
        this.distributorId = distributorId;
        this.vehicleId = vehicleId;
        this.customerId = customerId;
        this.warehouseId = warehouseId;
        this.km = km;
        this.complaint = complaint;
        this.diagnosis = diagnosis;
        this.status = status;
        this.lines = new ArrayList<>(lines);
        this.customerApprovedBy = customerApprovedBy;
        this.customerApprovedAt = customerApprovedAt;
        this.cancelReason = cancelReason;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.closedAt = closedAt;
        this.version = version;
    }

    public static WorkOrder open(String number, UUID dealerId, Vehicle vehicle, UUID customerId, UUID warehouseId,
                                 String complaint, UUID userId, Instant now) {
        if (complaint == null || complaint.isBlank()) {
            throw new DomainException("work-order.complaint-required", "Müşteri şikâyeti / talebi zorunlu");
        }
        return new WorkOrder(UUID.randomUUID(), number, dealerId, vehicle.distributorId(), vehicle.id(), customerId, warehouseId,
                vehicle.lastKm(), complaint.trim(), null, WorkOrderStatus.RECEIVED, List.of(), null, null, null, now, userId, null, 0);
    }

    // --- satırlar ---

    public void addLine(WorkOrderLine line) {
        requireLinesEditable();
        lines.add(line);
        if (status == WorkOrderStatus.RECEIVED) {
            status = WorkOrderStatus.DIAGNOSIS;
        }
    }

    public WorkOrderLine removeLine(UUID lineId) {
        requireLinesEditable();
        WorkOrderLine line = line(lineId);
        lines.remove(line);
        return line;
    }

    public void replaceLine(WorkOrderLine updated) {
        int i = lines.indexOf(line(updated.id()));
        lines.set(i, updated);
    }

    public WorkOrderLine line(UUID lineId) {
        return lines.stream().filter(l -> l.id().equals(lineId)).findFirst()
                .orElseThrow(() -> new DomainException("work-order.line-not-found", "Satır bulunamadı"));
    }

    // --- durum geçişleri ---

    public void startDiagnosis() {
        requireStatus(WorkOrderStatus.RECEIVED);
        status = WorkOrderStatus.DIAGNOSIS;
    }

    /** Teşhis yazıldı, satırlar hazır: müşteriye fiyat verilir. */
    public void requestCustomerApproval(String diagnosisText) {
        requireStatus(WorkOrderStatus.DIAGNOSIS);
        if (lines.isEmpty()) {
            throw new DomainException("work-order.no-lines", "Müşteri onayı için en az bir satır olmalı");
        }
        if (diagnosisText == null || diagnosisText.isBlank()) {
            throw new DomainException("work-order.diagnosis-required", "Teşhis açıklaması zorunlu");
        }
        diagnosis = diagnosisText.trim();
        status = WorkOrderStatus.AWAITING_CUSTOMER_APPROVAL;
    }

    /** Müşteri onayladı. Eksik parça varsa "parça bekliyor", yoksa doğrudan "işlemde". */
    public void recordCustomerApproval(String approvedBy, Instant now) {
        requireStatus(WorkOrderStatus.AWAITING_CUSTOMER_APPROVAL);
        if (approvedBy == null || approvedBy.isBlank()) {
            throw new DomainException("work-order.approver-required", "Onaylayan kişi ve kanal yazılmalı (ör. 'Ahmet Bey, telefonla')");
        }
        customerApprovedBy = approvedBy.trim();
        customerApprovedAt = now;
        status = missingParts() ? WorkOrderStatus.WAITING_PARTS : WorkOrderStatus.IN_PROGRESS;
    }

    /** Eksik parçalar rezerve edildikten sonra çağrılır; hâlâ eksik varsa durum değişmez. */
    public boolean resumeIfPartsReady() {
        requireStatus(WorkOrderStatus.WAITING_PARTS);
        if (missingParts()) {
            return false;
        }
        status = WorkOrderStatus.IN_PROGRESS;
        return true;
    }

    /** Ek iş ya da değişiklik: teşhise döner, müşteri onayı yeniden alınır. Rezervasyonlar korunur. */
    public void revise() {
        if (status != WorkOrderStatus.AWAITING_CUSTOMER_APPROVAL && status != WorkOrderStatus.WAITING_PARTS
                && status != WorkOrderStatus.IN_PROGRESS) {
            throw invalidTransition("revize");
        }
        status = WorkOrderStatus.DIAGNOSIS;
        customerApprovedBy = null;
        customerApprovedAt = null;
    }

    public void complete(Instant now) {
        requireStatus(WorkOrderStatus.IN_PROGRESS);
        if (missingParts()) {
            throw new DomainException("work-order.parts-missing", "Rezerve edilmemiş parça varken iş emri tamamlanamaz");
        }
        status = WorkOrderStatus.COMPLETED;
        closedAt = now;
    }

    /** Araç teslim edildi. Fatura 6. aşamada bu adıma bağlanacak. */
    public void deliver() {
        requireStatus(WorkOrderStatus.COMPLETED);
        status = WorkOrderStatus.DELIVERED;
    }

    public void cancel(String reason, Instant now) {
        if (!status.open()) {
            throw invalidTransition("iptal");
        }
        if (reason == null || reason.isBlank()) {
            throw new DomainException("work-order.cancel-reason-required", "İptal nedeni zorunlu");
        }
        status = WorkOrderStatus.CANCELLED;
        cancelReason = reason.trim();
        closedAt = now;
    }

    public boolean missingParts() {
        return lines.stream().anyMatch(WorkOrderLine::awaitingStock);
    }

    public WorkOrderTotals totals() {
        return WorkOrderTotals.of(lines);
    }

    /** Parça satırlarının toplam FIFO maliyeti (tamamlanmış iş emrinde). */
    public Optional<Money> partsCost() {
        if (status != WorkOrderStatus.COMPLETED && status != WorkOrderStatus.DELIVERED) {
            return Optional.empty();
        }
        return Optional.of(lines.stream().filter(l -> l.cost() != null).map(WorkOrderLine::cost)
                .reduce(Money.zero(Money.TRY), Money::plus));
    }

    private void requireLinesEditable() {
        if (!status.linesEditable()) {
            throw new DomainException("work-order.lines-locked",
                    "Bu durumda satır değiştirilemez; önce iş emrini teşhise geri alın (revize)");
        }
    }

    private void requireStatus(WorkOrderStatus expected) {
        if (status != expected) {
            throw invalidTransition(expected.name());
        }
    }

    private DomainException invalidTransition(String action) {
        return new DomainException("work-order.invalid-transition",
                "Bu işlem şu anki durumda yapılamaz (durum: %s, beklenen: %s)".formatted(status, action));
    }

    public UUID id() { return id; }
    public String number() { return number; }
    public UUID dealerId() { return dealerId; }
    public UUID distributorId() { return distributorId; }
    public UUID vehicleId() { return vehicleId; }
    public UUID customerId() { return customerId; }
    public UUID warehouseId() { return warehouseId; }
    public int km() { return km; }
    public String complaint() { return complaint; }
    public String diagnosis() { return diagnosis; }
    public WorkOrderStatus status() { return status; }
    public List<WorkOrderLine> lines() { return List.copyOf(lines); }
    public String customerApprovedBy() { return customerApprovedBy; }
    public Instant customerApprovedAt() { return customerApprovedAt; }
    public String cancelReason() { return cancelReason; }
    public Instant createdAt() { return createdAt; }
    public UUID createdBy() { return createdBy; }
    public Instant closedAt() { return closedAt; }
    public long version() { return version; }
}
