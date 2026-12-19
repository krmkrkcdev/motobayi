package com.motobayi.accounting.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Fatura. Sahibi ({@code ownerId}) faturayı kendi defterinde tutan organizasyondur: satış faturasında satıcı,
 * ayna alış faturasında alıcı.
 *
 * <pre>
 * DRAFT ── kes ──→ ISSUED   (numara ve tarih kesilirken verilir; kesilen fatura değişmez)
 * </pre>
 *
 * Düzeltme iade faturasıyla yapılır. Organizasyonlar arası kesilen faturanın karşı tarafta ters türde bir aynası
 * oluşur ({@link #mirrorOf}); iki kayıt birbirini {@code counterpartInvoiceId} ile gösterir.
 */
public class Invoice {

    public static final int MAX_TERM_DAYS = 365;

    /** Faturadaki karşı taraf: cari hesap ve faturaya kopyalanan adı ve vergi numarası. */
    public record Counterparty(UUID accountId, String name, String taxNumber, UUID organizationIdOrNull) {
        public Counterparty {
            Objects.requireNonNull(accountId);
        }
    }

    /** Faturanın doğduğu belge (iş emri, garanti başvurusu, transfer, iade edilen fatura). */
    public record Source(SourceType type, UUID id, String number) {
        public static final Source MANUAL = new Source(SourceType.MANUAL, null, null);
    }

    private final UUID id;
    private final UUID ownerId;
    private final InvoiceType type;
    private InvoiceStatus status;
    private String number;
    private Counterparty counterparty;
    private final Source source;
    private final boolean mirror;
    private UUID counterpartInvoiceId;
    private String counterpartNumber;
    private final UUID originalInvoiceId;
    private final String originalNumber;
    private LocalDate issueDate;
    private int paymentTermDays;
    private String note;
    private List<InvoiceLine> lines;
    private Money paid;
    private Money returned;
    private final UUID createdBy;
    private final Instant createdAt;
    private UUID issuedBy;
    private Instant issuedAt;
    private final long version;

    public Invoice(UUID id, UUID ownerId, InvoiceType type, InvoiceStatus status, String number, Counterparty counterparty,
                   Source source, boolean mirror, UUID counterpartInvoiceId, String counterpartNumber, UUID originalInvoiceId,
                   String originalNumber, LocalDate issueDate, int paymentTermDays, String note, List<InvoiceLine> lines,
                   Money paid, Money returned, UUID createdBy, Instant createdAt, UUID issuedBy, Instant issuedAt, long version) {
        this.id = Objects.requireNonNull(id);
        this.ownerId = Objects.requireNonNull(ownerId);
        this.type = Objects.requireNonNull(type);
        this.status = status;
        this.number = number;
        this.counterparty = counterparty;
        this.source = source;
        this.mirror = mirror;
        this.counterpartInvoiceId = counterpartInvoiceId;
        this.counterpartNumber = counterpartNumber;
        this.originalInvoiceId = originalInvoiceId;
        this.originalNumber = originalNumber;
        this.issueDate = issueDate;
        this.paymentTermDays = paymentTermDays;
        this.note = note;
        this.lines = new ArrayList<>(lines);
        this.paid = paid;
        this.returned = returned;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.issuedBy = issuedBy;
        this.issuedAt = issuedAt;
        this.version = version;
    }

    // --- oluşturma ---

    /** Taslak: elle ya da olaydan. İade faturası taslaktan değil, kesilmiş faturadan doğar ({@link #createReturn}). */
    public static Invoice draft(UUID ownerId, InvoiceType type, Counterparty counterparty, Source source, List<InvoiceLine> lines,
                                int paymentTermDays, String note, UUID createdBy, Instant now) {
        if (type.isReturn()) {
            throw new DomainException("invoice.return-from-invoice", "İade faturası kesilmiş bir faturadan oluşturulur");
        }
        Objects.requireNonNull(counterparty);
        requireLines(lines);
        return new Invoice(UUID.randomUUID(), ownerId, type, InvoiceStatus.DRAFT, null, counterparty, source, false, null, null,
                null, null, null, term(paymentTermDays), blankToNull(note), lines, zero(), zero(), createdBy, now, null, null, 0);
    }

    /**
     * Karşı taraftaki ayna fatura: ters türde, aynı satırlarla ve hemen kesilmiş olarak oluşur (kullanıcı kararı).
     * Satırlar kaynağın satırlarını gösterir; iade olduğunda iki taraftaki satır eşleştirilir.
     *
     * @param originalOfMirrorOrNull iade faturasının aynasında, iadesi yapılan faturanın karşı taraftaki aynası
     */
    public static Invoice mirrorOf(Invoice original, UUID mirrorOwnerId, Counterparty counterparty, String number,
                                   Invoice originalOfMirrorOrNull, Instant now) {
        original.requireIssued();
        if (original.counterpartInvoiceId != null) {
            throw new DomainException("invoice.already-mirrored", "Bu faturanın aynası zaten var");
        }
        List<InvoiceLine> copied = original.lines.stream().map(l -> l.copy(l.quantity(), l.id())).toList();
        Invoice m = new Invoice(UUID.randomUUID(), mirrorOwnerId, original.type.mirror(), InvoiceStatus.ISSUED, number, counterparty,
                original.source, true, original.id, original.number,
                originalOfMirrorOrNull == null ? null : originalOfMirrorOrNull.id,
                originalOfMirrorOrNull == null ? null : originalOfMirrorOrNull.number,
                original.issueDate, original.paymentTermDays, original.note, copied, zero(), zero(), original.issuedBy, now,
                original.issuedBy, now, 0);
        original.counterpartInvoiceId = m.id;
        original.counterpartNumber = number;
        return m;
    }

    // --- taslak ---

    /** Elle oluşturulan taslağın her şeyi değişebilir. */
    public void edit(Counterparty newCounterparty, List<InvoiceLine> newLines, int termDays, String newNote) {
        requireDraft();
        if (source.type().automatic()) {
            throw new DomainException("invoice.source-locked",
                    "Bu taslak %s belgesinden geldi; satırları ve carisi değiştirilemez, yalnızca vade ve not".formatted(source.number()));
        }
        requireLines(newLines);
        counterparty = Objects.requireNonNull(newCounterparty);
        lines = new ArrayList<>(newLines);
        paymentTermDays = term(termDays);
        note = blankToNull(newNote);
    }

    /** Olaydan gelen taslakta da vade ve not değişebilir. */
    public void editTerms(int termDays, String newNote) {
        requireDraft();
        paymentTermDays = term(termDays);
        note = blankToNull(newNote);
    }

    public void requireDeletable() {
        requireDraft();
        if (source.type().automatic()) {
            throw new DomainException("invoice.source-locked", "Olaydan gelen taslak silinemez; kesilip iade edilebilir");
        }
    }

    /** Numara ve tarih kesilirken verilir: taslaklar numara harcamaz, kesilen faturalar sıralı numaralanır. */
    public void issue(String newNumber, LocalDate today, UUID userId, Instant now) {
        requireDraft();
        number = Objects.requireNonNull(newNumber);
        issueDate = today;
        status = InvoiceStatus.ISSUED;
        issuedBy = userId;
        issuedAt = now;
    }

    // --- iade ---

    /**
     * Bu faturanın (seçilen satır ve miktarlarla) iadesi. İade faturası hemen kesilir; bu faturanın satırlarında iade
     * edilen miktar ve iade toplamı artar, açık tutar düşer.
     */
    public Invoice createReturn(Map<UUID, BigDecimal> quantities, String returnNumber, LocalDate today, String returnNote,
                                UUID userId, Instant now) {
        requireIssued();
        if (type.isReturn()) {
            throw new DomainException("invoice.return-of-return", "İade faturasının iadesi yapılamaz");
        }
        if (quantities.isEmpty() || quantities.values().stream().allMatch(q -> q == null || q.signum() == 0)) {
            throw new DomainException("invoice.no-lines", "İade için en az bir satır ve miktar seçilmeli");
        }
        List<InvoiceLine> returnLines = new ArrayList<>();
        Map<UUID, BigDecimal> applied = new HashMap<>();
        for (InvoiceLine line : lines) {
            BigDecimal q = quantities.get(line.id());
            if (q != null && q.signum() != 0) {
                line.withReturned(q);   // sınır kontrolü
                returnLines.add(line.copy(q, line.id()));
                applied.put(line.id(), q);
            }
        }
        if (applied.size() != quantities.entrySet().stream().filter(e -> e.getValue() != null && e.getValue().signum() != 0).count()) {
            throw new DomainException("invoice.unknown-line", "İade satırı bu faturaya ait değil");
        }
        registerReturn(applied);
        Invoice r = new Invoice(UUID.randomUUID(), ownerId, type.returnType(), InvoiceStatus.ISSUED, returnNumber, counterparty,
                new Source(SourceType.RETURN, id, number), false, null, null, id, number, today, 0, blankToNull(returnNote),
                returnLines, zero(), zero(), userId, now, userId, now, 0);
        returned = returned.plus(r.gross());
        return r;
    }

    /** Karşı tarafta kesilen iadenin bu taraftaki eşi: aynı satırların iade miktarı ve iade toplamı. */
    public void registerCounterpartReturn(Map<UUID, BigDecimal> quantitiesByMyLine, Money gross) {
        registerReturn(quantitiesByMyLine);
        returned = returned.plus(gross);
    }

    private void registerReturn(Map<UUID, BigDecimal> quantities) {
        List<InvoiceLine> updated = new ArrayList<>();
        for (InvoiceLine line : lines) {
            BigDecimal q = quantities.get(line.id());
            updated.add(q == null ? line : line.withReturned(q));
        }
        lines = updated;
    }

    /**
     * İki eş faturanın (asıl ve aynası) satır eşlemesi: bu faturanın satırı → karşı faturanın satırı.
     * Ayna satırları asıl satırın kimliğini {@code sourceLineId} olarak taşır.
     */
    public Map<UUID, UUID> pairLinesWith(Invoice counterpart) {
        Map<UUID, UUID> pairs = new HashMap<>();
        for (InvoiceLine mine : lines) {
            for (InvoiceLine theirs : counterpart.lines) {
                if (Objects.equals(mine.sourceLineId(), theirs.id()) || Objects.equals(theirs.sourceLineId(), mine.id())) {
                    pairs.put(mine.id(), theirs.id());
                }
            }
        }
        return pairs;
    }

    // --- ödeme ---

    /** Tahsilat ya da ödemenin bu faturaya düşen payı. */
    public void allocate(Money amount) {
        requireIssued();
        if (type.isReturn()) {
            throw new DomainException("payment.return-invoice", "İade faturasına tahsilat/ödeme dağıtılamaz; iade asıl faturanın açığını düşürür");
        }
        if (amount.isNegative() || amount.isZero()) {
            throw new DomainException("payment.invalid-amount", "Dağıtılan tutar sıfırdan büyük olmalı");
        }
        if (amount.compareTo(open()) > 0) {
            throw new DomainException("payment.over-allocation",
                    "%s faturasının açık tutarı %s; daha fazlası dağıtılamaz".formatted(number, open().amount().toPlainString()));
        }
        paid = paid.plus(amount);
    }

    // --- hesaplar ---

    public Money net() {
        return lines.stream().map(InvoiceLine::net).reduce(zero(), Money::plus);
    }

    public Money vat() {
        return lines.stream().map(InvoiceLine::vat).reduce(zero(), Money::plus);
    }

    public Money gross() {
        return net().plus(vat());
    }

    /** Açık tutar = toplam − tahsilat/ödeme − iadeler (iadeler ödenmiş faturada cariye alacak olarak kalır, burada sıfıra iner). */
    public Money open() {
        if (status != InvoiceStatus.ISSUED || type.isReturn()) {
            return zero();
        }
        Money o = gross().minus(paid).minus(returned);
        return o.isNegative() ? zero() : o;
    }

    public PaymentStatus paymentStatus() {
        if (status != InvoiceStatus.ISSUED || type.isReturn()) {
            return null;
        }
        if (open().isZero()) {
            return PaymentStatus.PAID;
        }
        return paid.isZero() && returned.isZero() ? PaymentStatus.UNPAID : PaymentStatus.PARTIAL;
    }

    public LocalDate dueDate() {
        return issueDate == null ? null : issueDate.plusDays(paymentTermDays);
    }

    public boolean overdue(LocalDate today) {
        return dueDate() != null && !open().isZero() && dueDate().isBefore(today);
    }

    public boolean issued() {
        return status == InvoiceStatus.ISSUED;
    }

    // --- kurallar ---

    private void requireDraft() {
        if (status != InvoiceStatus.DRAFT) {
            throw new DomainException("invoice.not-draft", "Kesilmiş fatura değiştirilemez; düzeltme iade faturasıyla yapılır");
        }
    }

    private void requireIssued() {
        if (status != InvoiceStatus.ISSUED) {
            throw new DomainException("invoice.not-issued", "Bu işlem yalnızca kesilmiş faturada yapılır");
        }
    }

    private static void requireLines(List<InvoiceLine> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new DomainException("invoice.no-lines", "Faturada en az bir satır olmalı");
        }
    }

    private static int term(int days) {
        if (days < 0 || days > MAX_TERM_DAYS) {
            throw new DomainException("invoice.invalid-term", "Vade 0 ile %d gün arasında olmalı".formatted(MAX_TERM_DAYS));
        }
        return days;
    }

    private static Money zero() {
        return Money.zero(Money.TRY);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    // --- erişim ---

    public UUID id() { return id; }
    public UUID ownerId() { return ownerId; }
    public InvoiceType type() { return type; }
    public InvoiceStatus status() { return status; }
    public String number() { return number; }
    public Counterparty counterparty() { return counterparty; }
    public Source source() { return source; }
    public boolean mirror() { return mirror; }
    public UUID counterpartInvoiceId() { return counterpartInvoiceId; }
    public String counterpartNumber() { return counterpartNumber; }
    public UUID originalInvoiceId() { return originalInvoiceId; }
    public String originalNumber() { return originalNumber; }
    public LocalDate issueDate() { return issueDate; }
    public int paymentTermDays() { return paymentTermDays; }
    public String note() { return note; }
    public List<InvoiceLine> lines() { return List.copyOf(lines); }
    public Money paid() { return paid; }
    public Money returned() { return returned; }
    public UUID createdBy() { return createdBy; }
    public Instant createdAt() { return createdAt; }
    public UUID issuedBy() { return issuedBy; }
    public Instant issuedAt() { return issuedAt; }
    public long version() { return version; }
}
