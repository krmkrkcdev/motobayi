package com.motobayi.warranty.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Garanti başvurusu: tamamlanmış bir iş emrindeki garanti satırlarının distribütörden talep edilmesi.
 *
 * <ul>
 *   <li>İş emri tamamlanınca taslak olarak kendiliğinden oluşur; bayi kontrol edip gönderir.</li>
 *   <li>Gönderme süresi distribütör politikasındadır; taslak oluşurken son gün hesaplanıp kopyalanır.</li>
 *   <li>Distribütör satır satır karar verir (tam, kısmi, red) ya da ek bilgi ister.</li>
 *   <li>Onaylanan tutar için bayi distribütöre fatura keser (6. aşama).</li>
 * </ul>
 */
public class WarrantyClaim {

    private final UUID id;
    private final String number;
    private final UUID workOrderId;
    private final String workOrderNumber;
    private final UUID dealerId;
    private final UUID distributorId;
    private final UUID vehicleId;
    private final String vin;
    private final UUID modelId;
    private final LocalDate warrantyStart;
    private final int km;
    private final String complaint;
    private final String diagnosis;
    private final Instant repairedAt;
    private final LocalDate submitDeadline;
    private ClaimStatus status;
    private final List<ClaimLine> lines;
    private final List<ClaimEvent> history;
    private Instant submittedAt;
    private Instant decidedAt;
    private final Instant createdAt;
    private final long version;

    public WarrantyClaim(UUID id, String number, UUID workOrderId, String workOrderNumber, UUID dealerId, UUID distributorId,
                         UUID vehicleId, String vin, UUID modelId, LocalDate warrantyStart, int km, String complaint,
                         String diagnosis, Instant repairedAt, LocalDate submitDeadline, ClaimStatus status,
                         List<ClaimLine> lines, List<ClaimEvent> history, Instant submittedAt, Instant decidedAt,
                         Instant createdAt, long version) {
        this.id = Objects.requireNonNull(id);
        this.number = Objects.requireNonNull(number);
        this.workOrderId = Objects.requireNonNull(workOrderId);
        this.workOrderNumber = workOrderNumber;
        this.dealerId = Objects.requireNonNull(dealerId);
        this.distributorId = Objects.requireNonNull(distributorId);
        this.vehicleId = vehicleId;
        this.vin = vin;
        this.modelId = modelId;
        this.warrantyStart = warrantyStart;
        this.km = km;
        this.complaint = complaint;
        this.diagnosis = diagnosis;
        this.repairedAt = repairedAt;
        this.submitDeadline = Objects.requireNonNull(submitDeadline);
        this.status = Objects.requireNonNull(status);
        this.lines = new ArrayList<>(lines);
        this.history = new ArrayList<>(history);
        this.submittedAt = submittedAt;
        this.decidedAt = decidedAt;
        this.createdAt = createdAt;
        this.version = version;
    }

    /** Tamamlanan iş emrinin garanti satırlarından taslak. Garanti satırı yoksa başvuru da yoktur. */
    public static WarrantyClaim draft(String number, Source source, List<ClaimLine> lines, LocalDate submitDeadline, Instant now) {
        if (lines.isEmpty()) {
            throw new DomainException("claim.no-lines", "Garanti satırı olmayan iş emri için başvuru oluşmaz");
        }
        var created = new ClaimEvent(UUID.randomUUID(), now, null, null, ClaimEvent.Action.CREATED,
                "İş emri " + source.workOrderNumber() + " tamamlandı; taslak oluştu");
        return new WarrantyClaim(UUID.randomUUID(), number, source.workOrderId(), source.workOrderNumber(), source.dealerId(),
                source.distributorId(), source.vehicleId(), source.vin(), source.modelId(), source.warrantyStart(), source.km(),
                source.complaint(), source.diagnosis(), source.repairedAt(), submitDeadline, ClaimStatus.DRAFT, lines,
                List.of(created), null, null, now, 0);
    }

    /** Başvurunun kaynağı olan iş emrinin özeti (olaydan gelir). */
    public record Source(UUID workOrderId, String workOrderNumber, UUID dealerId, UUID distributorId, UUID vehicleId,
                         String vin, UUID modelId, LocalDate warrantyStart, int km, String complaint, String diagnosis,
                         Instant repairedAt) {
    }

    // --- bayi ---

    /** Bayi taslağı gönderir; son gün geçtiyse gönderemez. Not isteğe bağlı (ör. arızanın oluş biçimi). */
    public void submit(UUID actorId, String actorName, String note, LocalDate today, Instant now) {
        requireStatus(ClaimStatus.DRAFT, "claim.not-draft", "Yalnızca taslak başvuru gönderilebilir");
        if (today.isAfter(submitDeadline)) {
            throw new DomainException("claim.deadline-passed",
                    "Başvuru süresi " + submitDeadline + " tarihinde doldu; distribütör politikası gereği gönderilemez");
        }
        status = ClaimStatus.SUBMITTED;
        submittedAt = now;
        record(now, actorId, actorName, ClaimEvent.Action.SUBMITTED, blankToNull(note));
    }

    /** Distribütörün sorusuna yanıt; başvuru yeniden değerlendirmeye gider. */
    public void respond(UUID actorId, String actorName, String answer, Instant now) {
        requireStatus(ClaimStatus.INFO_REQUESTED, "claim.no-question", "Yanıt bekleyen bir soru yok");
        record(now, actorId, actorName, ClaimEvent.Action.RESPONDED, required(answer, "claim.answer-required", "Yanıt gerekli"));
        status = ClaimStatus.SUBMITTED;
    }

    // --- distribütör ---

    /** Karar vermeden önce bayiden ek bilgi (ör. yakın çekim fotoğraf, arıza kodu) istenir. */
    public void requestInfo(UUID actorId, String actorName, String question, Instant now) {
        requireStatus(ClaimStatus.SUBMITTED, "claim.not-awaiting-decision", "Başvuru karar beklemiyor");
        record(now, actorId, actorName, ClaimEvent.Action.INFO_REQUESTED, required(question, "claim.question-required", "Soru gerekli"));
        status = ClaimStatus.INFO_REQUESTED;
    }

    /**
     * Satır kararları. Her satır için karar verilmeli; sonuç satırlardan çıkar: hepsi tam onay → onaylandı,
     * hepsi red → reddedildi, diğer her durum → kısmen onaylandı.
     */
    public void decide(Map<UUID, LineDecisionInput> decisions, UUID actorId, String actorName, String note, Instant now) {
        requireStatus(ClaimStatus.SUBMITTED, "claim.not-awaiting-decision", "Başvuru karar beklemiyor");
        if (!decisions.keySet().equals(lines.stream().map(ClaimLine::id).collect(java.util.stream.Collectors.toSet()))) {
            throw new DomainException("claim.decision-incomplete", "Her satır için tek bir karar verilmeli");
        }
        lines.replaceAll(l -> {
            LineDecisionInput in = decisions.get(l.id());
            return l.decide(in.decision(), in.partialAmount(), in.note());
        });
        boolean allApproved = lines.stream().allMatch(l -> l.decision() == ClaimLine.Decision.APPROVED);
        boolean allRejected = lines.stream().allMatch(l -> l.decision() == ClaimLine.Decision.REJECTED);
        status = allApproved ? ClaimStatus.APPROVED : allRejected ? ClaimStatus.REJECTED : ClaimStatus.PARTIALLY_APPROVED;
        decidedAt = now;
        record(now, actorId, actorName, ClaimEvent.Action.DECIDED, blankToNull(note));
    }

    // --- tutarlar ---

    public Money claimedNet() {
        return sum(lines.stream().map(ClaimLine::claimedNet).toList());
    }

    public Money claimedVat() {
        return sum(lines.stream().map(ClaimLine::claimedVat).toList());
    }

    /** Karar verilmeden null. */
    public Money approvedNet() {
        return status.decided() ? sum(lines.stream().map(ClaimLine::approvedNet).toList()) : null;
    }

    public Money approvedVat() {
        return status.decided() ? sum(lines.stream().map(ClaimLine::approvedVat).toList()) : null;
    }

    /** Son gün geçmiş ve hâlâ taslak: artık gönderilemez. */
    public boolean expired(LocalDate today) {
        return status == ClaimStatus.DRAFT && today.isAfter(submitDeadline);
    }

    private Money sum(List<Money> amounts) {
        Money total = Money.zero(lines.getFirst().unitPrice().currency());
        for (Money m : amounts) {
            total = total.plus(m);
        }
        return total;
    }

    private void record(Instant at, UUID actorId, String actorName, ClaimEvent.Action action, String note) {
        history.add(new ClaimEvent(UUID.randomUUID(), at, actorId, actorName, action, note));
    }

    private void requireStatus(ClaimStatus expected, String code, String message) {
        if (status != expected) {
            throw new DomainException(code, message);
        }
    }

    private static String required(String text, String code, String message) {
        String t = blankToNull(text);
        if (t == null) {
            throw new DomainException(code, message);
        }
        return t;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public UUID id() { return id; }
    public String number() { return number; }
    public UUID workOrderId() { return workOrderId; }
    public String workOrderNumber() { return workOrderNumber; }
    public UUID dealerId() { return dealerId; }
    public UUID distributorId() { return distributorId; }
    public UUID vehicleId() { return vehicleId; }
    public String vin() { return vin; }
    public UUID modelId() { return modelId; }
    public LocalDate warrantyStart() { return warrantyStart; }
    public int km() { return km; }
    public String complaint() { return complaint; }
    public String diagnosis() { return diagnosis; }
    public Instant repairedAt() { return repairedAt; }
    public LocalDate submitDeadline() { return submitDeadline; }
    public ClaimStatus status() { return status; }
    public List<ClaimLine> lines() { return List.copyOf(lines); }
    public List<ClaimEvent> history() { return List.copyOf(history); }
    public Instant submittedAt() { return submittedAt; }
    public Instant decidedAt() { return decidedAt; }
    public Instant createdAt() { return createdAt; }
    public long version() { return version; }
}
