package com.motobayi.accounting.application;

import com.motobayi.accounting.application.port.InvoiceEventPublisher;
import com.motobayi.accounting.application.port.InvoiceRepository;
import com.motobayi.accounting.application.port.InvoiceRepository.Summary;
import com.motobayi.accounting.application.port.LedgerRepository;
import com.motobayi.accounting.application.port.PaymentRepository;
import com.motobayi.accounting.application.port.PaymentRepository.InvoicePayment;
import com.motobayi.accounting.domain.Account;
import com.motobayi.accounting.domain.AccountingScope;
import com.motobayi.accounting.domain.Invoice;
import com.motobayi.accounting.domain.InvoiceLine;
import com.motobayi.accounting.domain.InvoiceStatus;
import com.motobayi.accounting.domain.InvoiceType;
import com.motobayi.accounting.domain.LedgerEntry;
import com.motobayi.accounting.domain.PaymentDirection;
import com.motobayi.accounting.domain.PaymentStatus;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Faturalar: elle taslak, kesme, ayna fatura, iade.
 *
 * <p>Kesme tek transaction'dır: numara, cari hareket, (organizasyonlar arasıysa) karşı tarafın ayna faturası ve onun
 * cari hareketi, "fatura kesildi" olayları. Biri başarısız olursa hiçbiri olmaz; iki defter hiçbir an tutarsız kalmaz.
 */
@Service
public class InvoiceService {

    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final LedgerRepository ledger;
    private final AccountService accounts;
    private final InvoiceEventPublisher events;
    private final Clock clock;

    public InvoiceService(InvoiceRepository invoices, PaymentRepository payments, LedgerRepository ledger, AccountService accounts,
                          InvoiceEventPublisher events, Clock clock) {
        this.invoices = invoices;
        this.payments = payments;
        this.ledger = ledger;
        this.accounts = accounts;
        this.events = events;
        this.clock = clock;
    }

    /** Elle girilen satır. */
    public record LineInput(String code, String description, BigDecimal quantity, BigDecimal unitPrice, BigDecimal vatRate) {
    }

    public record Filter(Collection<InvoiceType> types, Collection<InvoiceStatus> statuses, PaymentStatus paymentStatus,
                         UUID accountId, UUID sourceId, String text, boolean overdue) {
    }

    public record Listed(Summary summary, String ownerName, boolean overdue) {
    }

    /** Fatura ekranı: fatura, sahibinin adı, iadeleri, tahsilat/ödemeleri ve vade durumu. */
    public record View(Invoice invoice, String ownerName, List<Summary> returns, List<InvoicePayment> payments, boolean overdue) {
    }

    // --- sorgular ---

    @Transactional(readOnly = true)
    public PageResult<Listed> list(AccountingScope scope, Filter f, PageQuery page) {
        LocalDate today = LocalDate.now(clock);
        PageResult<Summary> result = invoices.search(new InvoiceRepository.Query(scope.ownerFilter(), f.types(), f.statuses(),
                f.paymentStatus(), f.accountId(), f.sourceId(), f.text(), f.overdue() ? today : null), page);
        Map<UUID, String> names = accounts.names(result.content().stream().map(Summary::ownerId).distinct().toList());
        return result.map(s -> new Listed(s, names.get(s.ownerId()),
                s.dueDate() != null && !s.open().isZero() && s.dueDate().isBefore(today)));
    }

    @Transactional(readOnly = true)
    public View get(AccountingScope scope, UUID id) {
        Invoice i = load(id);
        scope.requireCanView(i.ownerId());
        return view(i);
    }

    /** Tahsilat/ödeme formu için carinin açık faturaları. */
    @Transactional(readOnly = true)
    public List<Summary> open(AccountingScope scope, UUID accountId, PaymentDirection direction) {
        Account a = accounts.load(accountId);
        scope.requireCanView(a.ownerId());
        return invoices.open(accountId, direction.closes());
    }

    // --- taslak ---

    @Transactional
    public View create(AccountingScope scope, UUID userId, InvoiceType type, UUID accountId, List<LineInput> lines, int termDays,
                       String note) {
        scope.requireBook();
        if (type.isReturn()) {
            throw new DomainException("invoice.return-from-invoice", "İade faturası kesilmiş bir faturadan oluşturulur");
        }
        Invoice draft = Invoice.draft(scope.organizationId(), type, counterparty(scope, accountId), Invoice.Source.MANUAL,
                lines(lines), termDays, note, userId, clock.instant());
        return view(invoices.save(draft));
    }

    @Transactional
    public View update(AccountingScope scope, UUID id, long version, UUID accountIdOrNull, List<LineInput> linesOrNull, int termDays,
                       String note) {
        Invoice i = loadForUpdate(scope, id, version);
        if (accountIdOrNull == null && linesOrNull == null) {
            i.editTerms(termDays, note);
        } else {
            i.edit(counterparty(scope, accountIdOrNull == null ? i.counterparty().accountId() : accountIdOrNull),
                    linesOrNull == null ? i.lines() : lines(linesOrNull), termDays, note);
        }
        return view(invoices.save(i));
    }

    @Transactional
    public void delete(AccountingScope scope, UUID id, long version) {
        Invoice i = loadForUpdate(scope, id, version);
        i.requireDeletable();
        invoices.delete(i);
    }

    // --- kesme ---

    @Transactional
    public View issue(AccountingScope scope, UUID userId, UUID id, long version) {
        Invoice i = loadForUpdate(scope, id, version);
        i.issue(number(i.type()), LocalDate.now(clock), userId, clock.instant());
        Invoice mirror = null;
        if (i.counterparty().organizationIdOrNull() != null) {
            // Karşı taraf platformda: onun defterinde, bizim adımıza açılmış caride ters türde ayna fatura (kullanıcı kararı:
            // onay beklemeden kaydolur).
            Account ours = accounts.ensureOrganization(i.counterparty().organizationIdOrNull(), i.ownerId());
            mirror = Invoice.mirrorOf(i, ours.ownerId(), counterparty(ours), number(i.type().mirror()), null, clock.instant());
        }
        Invoice saved = record(i);
        if (mirror != null) {
            record(mirror);
        }
        return view(saved);
    }

    // --- iade ---

    /**
     * Kesilmiş faturanın seçilen satır ve miktarlarla iadesi. İade faturası hemen kesilir (bir düzeltme kaydıdır, taslağa
     * gerek yok). Asıl fatura organizasyonlar arasıysa iadenin de aynası oluşur ve karşı taraftaki eş faturanın iade
     * miktarları aynı transaction'da güncellenir.
     */
    @Transactional
    public View createReturn(AccountingScope scope, UUID userId, UUID id, long version, Map<UUID, BigDecimal> quantities, String note) {
        Invoice original = loadForUpdate(scope, id, version);
        Invoice ret = original.createReturn(quantities, number(original.type().returnType()), LocalDate.now(clock), note, userId,
                clock.instant());
        Invoice counterpart = null;
        Invoice mirror = null;
        if (original.counterpartInvoiceId() != null) {
            counterpart = load(original.counterpartInvoiceId());
            Map<UUID, UUID> pairs = original.pairLinesWith(counterpart);
            Map<UUID, BigDecimal> theirQuantities = new HashMap<>();
            quantities.forEach((lineId, q) -> {
                if (q != null && q.signum() != 0) {
                    theirQuantities.put(pairs.get(lineId), q);
                }
            });
            counterpart.registerCounterpartReturn(theirQuantities, ret.gross());
            mirror = Invoice.mirrorOf(ret, counterpart.ownerId(), counterpart.counterparty(), number(ret.type().mirror()), counterpart,
                    clock.instant());
        }
        invoices.save(original);
        record(ret);
        if (counterpart != null) {
            invoices.save(counterpart);
            record(mirror);
        }
        return view(load(ret.id()));
    }

    // --- olaylardan (InvoiceDrafts) ---

    boolean existsForSource(UUID ownerId, com.motobayi.accounting.domain.SourceType type, UUID sourceId) {
        return invoices.existsForSource(ownerId, type, sourceId);
    }

    Invoice saveDraft(Invoice draft) {
        return invoices.save(draft);
    }

    // --- yardımcılar ---

    /** Kesilmiş faturayı kaydeder, deftere yazar ve "kesildi" olayını outbox'a koyar. */
    private Invoice record(Invoice i) {
        Invoice saved = invoices.save(i);
        ledger.append(LedgerEntry.forInvoice(saved, clock.instant()));
        events.issued(saved);
        return saved;
    }

    private String number(InvoiceType type) {
        return "%s-%d-%06d".formatted(type.prefix(), LocalDate.now(clock).getYear(), invoices.nextNumber());
    }

    private Invoice.Counterparty counterparty(AccountingScope scope, UUID accountId) {
        Account a = accounts.load(accountId);
        scope.requireOwner(a.ownerId());
        return counterparty(a);
    }

    static Invoice.Counterparty counterparty(Account a) {
        return new Invoice.Counterparty(a.id(), a.name(), a.taxNumber(), a.kind().organization() ? a.refId() : null);
    }

    private static List<InvoiceLine> lines(List<LineInput> inputs) {
        if (inputs == null) {
            return List.of();
        }
        return inputs.stream().map(l -> InvoiceLine.of(blankToNull(l.code()), l.description(), l.quantity(),
                l.unitPrice() == null ? null : Money.of(l.unitPrice(), Money.TRY), l.vatRate(), null)).toList();
    }

    Invoice load(UUID id) {
        return invoices.findById(id).orElseThrow(() -> new NotFoundException("invoice", id));
    }

    private Invoice loadForUpdate(AccountingScope scope, UUID id, long version) {
        Invoice i = load(id);
        scope.requireOwner(i.ownerId());
        if (i.version() != version) {
            throw new ConcurrencyConflictException("Fatura", i.number() == null ? "taslak" : i.number());
        }
        return i;
    }

    private View view(Invoice i) {
        return new View(i, accounts.names(List.of(i.ownerId())).get(i.ownerId()), invoices.returnsOf(i.id()),
                payments.forInvoice(i.id()), i.overdue(LocalDate.now(clock)));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
