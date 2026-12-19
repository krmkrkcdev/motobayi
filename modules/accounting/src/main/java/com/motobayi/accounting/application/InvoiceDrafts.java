package com.motobayi.accounting.application;

import com.motobayi.accounting.domain.Account;
import com.motobayi.accounting.domain.AccountKind;
import com.motobayi.accounting.domain.Invoice;
import com.motobayi.accounting.domain.InvoiceLine;
import com.motobayi.accounting.domain.InvoiceType;
import com.motobayi.accounting.domain.SourceType;
import com.motobayi.inventory.api.TransferEvents;
import com.motobayi.service.api.CustomerDirectory;
import com.motobayi.service.api.WorkOrderEvents;
import com.motobayi.shared.domain.Money;
import com.motobayi.warranty.api.WarrantyEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

/**
 * Diğer modüllerin olaylarından fatura taslağı (kullanıcı kararı: taslak oluşur, kullanıcı kontrol edip keser).
 * Her kaynak için en fazla bir taslak oluşur: olay iki kez gelse de ikincisi bir şey yapmaz (ayrıca veritabanında tekil indeks).
 *
 * <ul>
 *   <li>İş emri tamamlandı → bayinin müşteriye satış faturası (yalnızca "müşteri" ödeyenli satırlar).</li>
 *   <li>Garanti kararı → bayinin distribütöre satış faturası (onaylanan tutarlar); kesilince distribütörde ayna alış faturası.</li>
 *   <li>Transfer teslim alındı → gönderenin alıcıya satış faturası; kesilince alıcıda ayna alış faturası.</li>
 * </ul>
 */
@Service
public class InvoiceDrafts {

    /** Organizasyonlar arası faturada varsayılan vade; taslakta değiştirilebilir. */
    static final int ORGANIZATION_TERM_DAYS = 30;

    private static final Logger log = LoggerFactory.getLogger(InvoiceDrafts.class);

    private final InvoiceService invoices;
    private final AccountService accounts;
    private final CustomerDirectory customers;
    private final Clock clock;

    public InvoiceDrafts(InvoiceService invoices, AccountService accounts, CustomerDirectory customers, Clock clock) {
        this.invoices = invoices;
        this.accounts = accounts;
        this.customers = customers;
        this.clock = clock;
    }

    @Transactional
    public Optional<Invoice> fromWorkOrder(WorkOrderEvents.Completed e) {
        List<WorkOrderEvents.Line> lines = e.lines().stream().filter(l -> "CUSTOMER".equals(l.payer())).toList();
        if (lines.isEmpty() || invoices.existsForSource(e.dealerId(), SourceType.WORK_ORDER, e.workOrderId())) {
            return Optional.empty();
        }
        CustomerDirectory.CustomerRef customer = customers.find(e.customerId())
                .orElseThrow(() -> new IllegalStateException("İş emri müşterisi bulunamadı: " + e.customerId()));
        Account account = accounts.ensureLinked(e.dealerId(), AccountKind.CUSTOMER, customer.id(), customer.fullName(), null,
                customer.phone(), customer.email());
        List<InvoiceLine> invoiceLines = lines.stream().map(l -> InvoiceLine.of(l.code(), l.name(), l.quantity(),
                Money.of(l.unitPrice(), Money.TRY), l.vatRate(), l.lineId())).toList();
        return Optional.of(save(e.dealerId(), account, new Invoice.Source(SourceType.WORK_ORDER, e.workOrderId(), e.number()),
                invoiceLines, 0, "Araç: " + e.vin()));
    }

    @Transactional
    public Optional<Invoice> fromWarrantyDecision(WarrantyEvents.Decided e) {
        List<WarrantyEvents.Line> approved = e.lines().stream()
                .filter(l -> l.approvedNet() != null && l.approvedNet().signum() > 0).toList();
        if (approved.isEmpty() || invoices.existsForSource(e.dealerId(), SourceType.WARRANTY_CLAIM, e.claimId())) {
            return Optional.empty();
        }
        Account account = accounts.ensureOrganization(e.dealerId(), e.distributorId());
        List<InvoiceLine> lines = approved.stream().map(l -> InvoiceLine.of(l.code(),
                "PARTIAL".equals(l.decision()) ? l.name() + " (kısmi onay)" : l.name(), BigDecimal.ONE,
                Money.of(l.approvedNet(), Money.TRY), l.vatRate(), l.claimLineId())).toList();
        return Optional.of(save(e.dealerId(), account, new Invoice.Source(SourceType.WARRANTY_CLAIM, e.claimId(), e.number()),
                lines, ORGANIZATION_TERM_DAYS, "Garanti başvurusu " + e.number() + ", iş emri " + e.workOrderNumber()));
    }

    @Transactional
    public Optional<Invoice> fromTransfer(TransferEvents.Received e) {
        if (invoices.existsForSource(e.senderId(), SourceType.TRANSFER, e.transferId())) {
            return Optional.empty();
        }
        Account account = accounts.ensureOrganization(e.senderId(), e.receiverId());
        List<InvoiceLine> lines = e.lines().stream().map(l -> InvoiceLine.of(l.code(), l.name(), BigDecimal.valueOf(l.quantity()),
                Money.of(l.unitPrice(), Money.TRY), l.vatRate(), l.partId())).toList();
        return Optional.of(save(e.senderId(), account, new Invoice.Source(SourceType.TRANSFER, e.transferId(), e.number()), lines,
                ORGANIZATION_TERM_DAYS, "Stok transferi " + e.number()));
    }

    private Invoice save(java.util.UUID ownerId, Account account, Invoice.Source source, List<InvoiceLine> lines, int termDays,
                         String note) {
        Invoice draft = Invoice.draft(ownerId, InvoiceType.SALES, InvoiceService.counterparty(account), source, lines, termDays, note,
                null, clock.instant());
        Invoice saved = invoices.saveDraft(draft);
        log.info("Fatura taslağı oluştu: {} {} için ({} satır)", source.type(), source.number(), lines.size());
        return saved;
    }
}
