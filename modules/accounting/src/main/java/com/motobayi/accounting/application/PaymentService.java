package com.motobayi.accounting.application;

import com.motobayi.accounting.application.port.InvoiceRepository;
import com.motobayi.accounting.application.port.LedgerRepository;
import com.motobayi.accounting.application.port.PaymentRepository;
import com.motobayi.accounting.application.port.PaymentRepository.Summary;
import com.motobayi.accounting.domain.Account;
import com.motobayi.accounting.domain.AccountingScope;
import com.motobayi.accounting.domain.Invoice;
import com.motobayi.accounting.domain.LedgerEntry;
import com.motobayi.accounting.domain.Payment;
import com.motobayi.accounting.domain.PaymentDirection;
import com.motobayi.accounting.domain.PaymentMethod;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tahsilat ve ödeme. Kayıt, faturalara dağıtım ve cari hareket tek transaction'dır. Fatura sürümüyle korunur: aynı
 * faturaya aynı anda iki tahsilat dağıtılırsa ikincisi çakışma hatası alır, açık tutar hiçbir zaman eksiye düşmez.
 */
@Service
public class PaymentService {

    private final PaymentRepository payments;
    private final InvoiceRepository invoices;
    private final LedgerRepository ledger;
    private final AccountService accounts;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, InvoiceRepository invoices, LedgerRepository ledger, AccountService accounts,
                          Clock clock) {
        this.payments = payments;
        this.invoices = invoices;
        this.ledger = ledger;
        this.accounts = accounts;
        this.clock = clock;
    }

    public record AllocationInput(UUID invoiceId, BigDecimal amount) {
    }

    public record Listed(Summary summary, String ownerName) {
    }

    public record View(Payment payment, Account account, String ownerName) {
    }

    @Transactional(readOnly = true)
    public PageResult<Listed> list(AccountingScope scope, PaymentDirection direction, UUID accountId, String text, PageQuery page) {
        PageResult<Summary> result = payments.search(scope.ownerFilter(), direction, accountId, text, page);
        Map<UUID, String> names = accounts.names(result.content().stream().map(Summary::ownerId).distinct().toList());
        return result.map(s -> new Listed(s, names.get(s.ownerId())));
    }

    @Transactional(readOnly = true)
    public View get(AccountingScope scope, UUID id) {
        Payment p = payments.findById(id).orElseThrow(() -> new NotFoundException("Tahsilat/ödeme", id));
        scope.requireCanView(p.ownerId());
        return new View(p, accounts.load(p.accountId()), accounts.names(List.of(p.ownerId())).get(p.ownerId()));
    }

    @Transactional
    public View create(AccountingScope scope, UUID userId, PaymentDirection direction, UUID accountId, LocalDate date,
                       BigDecimal amount, PaymentMethod method, String note, List<AllocationInput> allocationInputs) {
        Account account = accounts.load(accountId);
        scope.requireOwner(account.ownerId());
        List<Invoice> touched = new ArrayList<>();
        List<Payment.Allocation> allocations = new ArrayList<>();
        for (AllocationInput a : allocationInputs == null ? List.<AllocationInput>of() : allocationInputs) {
            Invoice invoice = invoices.findById(a.invoiceId()).orElseThrow(() -> new NotFoundException("Fatura", a.invoiceId()));
            if (!invoice.counterparty().accountId().equals(accountId) || invoice.type() != direction.closes()) {
                throw new DomainException("payment.invoice-mismatch", direction == PaymentDirection.RECEIPT
                        ? "Tahsilat yalnızca bu carinin satış faturalarına dağıtılabilir"
                        : "Ödeme yalnızca bu carinin alış faturalarına dağıtılabilir");
            }
            Money share = Money.of(a.amount() == null ? BigDecimal.ZERO : a.amount(), Money.TRY);
            allocations.add(new Payment.Allocation(invoice.id(), invoice.number(), share));
            touched.add(invoice);
        }
        String number = "%s-%d-%06d".formatted(direction.prefix(), LocalDate.now(clock).getYear(), payments.nextNumber());
        Payment payment = Payment.record(account.ownerId(), direction, number, accountId, date,
                Money.of(amount == null ? BigDecimal.ZERO : amount, Money.TRY), method, note, allocations, userId,
                LocalDate.now(clock), clock.instant());
        for (int n = 0; n < touched.size(); n++) {
            Invoice invoice = touched.get(n);
            invoice.allocate(allocations.get(n).amount());
            invoices.save(invoice);
        }
        Payment saved = payments.insert(payment);
        ledger.append(LedgerEntry.forPayment(saved, clock.instant()));
        return get(scope, saved.id());
    }
}
