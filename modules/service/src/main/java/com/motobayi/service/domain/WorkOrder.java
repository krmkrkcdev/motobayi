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
    private final ServiceRules rules;
    private String diagnosis;
    private WorkOrderStatus status;
    private final List<WorkOrderLine> lines;
    private DistributorReview distributorReview;
    private String customerApprovedBy;
    private Instant customerApprovedAt;
    private String cancelReason;
    private final Instant createdAt;
    private final UUID createdBy;
    private Instant closedAt;
    private final long version;

    public WorkOrder(UUID id, String number, UUID dealerId, UUID distributorId, UUID vehicleId, UUID customerId,
                     UUID warehouseId, int km, String complaint, ServiceRules rules, String diagnosis, WorkOrderStatus status,
                     List<WorkOrderLine> lines, DistributorReview distributorReview, String customerApprovedBy,
                     Instant customerApprovedAt, String cancelReason,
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
        this.rules = Objects.requireNonNull(rules);
        this.diagnosis = diagnosis;
        this.status = status;
        this.lines = new ArrayList<>(lines);
        this.distributorReview = distributorReview;
        this.customerApprovedBy = customerApprovedBy;
        this.customerApprovedAt = customerApprovedAt;
        this.cancelReason = cancelReason;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.closedAt = closedAt;
        this.version = version;
    }

    public static WorkOrder open(String number, UUID dealerId, Vehicle vehicle, UUID customerId, UUID warehouseId,
                                 String complaint, ServiceRules rules, UUID userId, Instant now) {
        if (complaint == null || complaint.isBlank()) {
            throw new DomainException("work-order.complaint-required", "Müşteri şikâyeti / talebi zorunlu");
        }
        return new WorkOrder(UUID.randomUUID(), number, dealerId, vehicle.distributorId(), vehicle.id(), customerId, warehouseId,
                vehicle.lastKm(), complaint.trim(), rules, null, WorkOrderStatus.RECEIVED, List.of(), null, null, null, null, now,
                userId, null, 0);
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

    /**
     * Teşhis yazıldı, satırlar hazır: onaya gönderilir. Politika ön onay istiyorsa ve garanti satırı varsa önce
     * distribütöre (parasını o ödeyecek), yoksa doğrudan müşteriye gider.
     *
     * @param photoCount iş emrindeki fotoğraf sayısı (fotoğraflar ayrı saklanır; kural için sayısı yeter)
     */
    public void requestApproval(String diagnosisText, int photoCount) {
        requireStatus(WorkOrderStatus.DIAGNOSIS);
        if (lines.isEmpty()) {
            throw new DomainException("work-order.no-lines", "Onaya göndermek için en az bir satır olmalı");
        }
        if (diagnosisText == null || diagnosisText.isBlank()) {
            throw new DomainException("work-order.diagnosis-required", "Teşhis açıklaması zorunlu");
        }
        if (rules.photoPolicy() == PhotoPolicy.REQUIRED && photoCount == 0) {
            throw new DomainException("work-order.photo-required",
                    "Distribütör politikası gereği onaya göndermeden önce en az bir fotoğraf eklenmeli");
        }
        diagnosis = diagnosisText.trim();
        distributorReview = null;
        status = needsDistributorApproval() ? WorkOrderStatus.AWAITING_DISTRIBUTOR_APPROVAL : WorkOrderStatus.AWAITING_CUSTOMER_APPROVAL;
    }

    /** Ön onay gerekir mi: politika istiyor ve en az bir satırı garanti ödüyor. */
    public boolean needsDistributorApproval() {
        return rules.preApprovalRequired() && lines.stream().anyMatch(l -> l.payer() == Payer.WARRANTY);
    }

    /** Distribütör onayladı: iş emri müşteri onayına geçer. */
    public void approveByDistributor(UUID reviewerId, String reviewerName, String note, Instant now) {
        requireStatus(WorkOrderStatus.AWAITING_DISTRIBUTOR_APPROVAL);
        distributorReview = new DistributorReview(true, reviewerId, reviewerName, blankToNull(note), now);
        status = WorkOrderStatus.AWAITING_CUSTOMER_APPROVAL;
    }

    /** Distribütör reddetti: iş emri teşhise döner; bayi gerekçeyi görür, satırları düzeltip yeniden gönderir. */
    public void rejectByDistributor(UUID reviewerId, String reviewerName, String reason, Instant now) {
        requireStatus(WorkOrderStatus.AWAITING_DISTRIBUTOR_APPROVAL);
        if (reason == null || reason.isBlank()) {
            throw new DomainException("work-order.reject-reason-required", "Red gerekçesi zorunlu");
        }
        distributorReview = new DistributorReview(false, reviewerId, reviewerName, reason.trim(), now);
        status = WorkOrderStatus.DIAGNOSIS;
    }

    /** Fotoğraf eklenebilir mi: politika kapatmadıysa ve iş emri açıksa (onarım sonrası fotoğraf da eklenir). */
    public void requirePhotoAddable() {
        if (rules.photoPolicy() == PhotoPolicy.NONE) {
            throw new DomainException("work-order.photos-disabled", "Bu markada iş emrine fotoğraf eklenmiyor (distribütör politikası)");
        }
        if (!status.open()) {
            throw new DomainException("work-order.closed", "Kapanmış iş emrine fotoğraf eklenemez");
        }
    }

    /** Fotoğraf yalnızca teşhis bitmeden silinir: onaya gönderilen kanıt sonradan kaybolmamalı. */
    public void requirePhotoRemovable() {
        if (!status.linesEditable()) {
            throw new DomainException("work-order.photo-locked",
                    "Onaya gönderilmiş iş emrinin fotoğrafı silinemez; önce revize edin");
        }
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

    /** Ek iş ya da değişiklik: teşhise döner, onaylar (distribütör ve müşteri) yeniden alınır. Rezervasyonlar korunur. */
    public void revise() {
        if (status != WorkOrderStatus.AWAITING_DISTRIBUTOR_APPROVAL && status != WorkOrderStatus.AWAITING_CUSTOMER_APPROVAL
                && status != WorkOrderStatus.WAITING_PARTS && status != WorkOrderStatus.IN_PROGRESS) {
            throw invalidTransition("revize");
        }
        status = WorkOrderStatus.DIAGNOSIS;
        distributorReview = null;   // satırlar değişebilir: eski onay yeni tutarı kapsamaz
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

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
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
    public ServiceRules rules() { return rules; }
    public DistributorReview distributorReview() { return distributorReview; }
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
