package com.motobayi.accounting.adapter.in.web;

import com.motobayi.accounting.application.AccountService;
import com.motobayi.accounting.application.InvoiceService;
import com.motobayi.accounting.application.PaymentService;
import com.motobayi.accounting.application.port.InvoiceRepository;
import com.motobayi.accounting.application.port.LedgerRepository.StatementLine;
import com.motobayi.accounting.application.port.PaymentRepository;
import com.motobayi.accounting.domain.Account;
import com.motobayi.accounting.domain.AccountKind;
import com.motobayi.accounting.domain.Invoice;
import com.motobayi.accounting.domain.InvoiceLine;
import com.motobayi.accounting.domain.InvoiceStatus;
import com.motobayi.accounting.domain.InvoiceType;
import com.motobayi.accounting.domain.LedgerEntry;
import com.motobayi.accounting.domain.Payment;
import com.motobayi.accounting.domain.PaymentDirection;
import com.motobayi.accounting.domain.PaymentMethod;
import com.motobayi.accounting.domain.PaymentStatus;
import com.motobayi.accounting.domain.SourceType;
import com.motobayi.shared.domain.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

final class Dtos {

    private Dtos() {
    }

    private static BigDecimal amount(Money m) {
        return m == null ? null : m.amount();
    }

    // --- cari ---

    record AccountSummaryDto(UUID id, UUID ownerId, String ownerName, AccountKind kind, boolean linked, String code, String name,
                             String taxNumber, BigDecimal debit, BigDecimal credit, BigDecimal balance, BigDecimal overdue) {
        static AccountSummaryDto of(AccountService.Listed l) {
            var s = l.summary();
            return new AccountSummaryDto(s.id(), s.ownerId(), l.ownerName(), s.kind(), s.linked(), s.code(), s.name(),
                    s.taxNumber(), amount(s.debit()), amount(s.credit()), amount(s.balance()), amount(s.overdue()));
        }
    }

    record StatementLineDto(UUID id, LocalDate date, LedgerEntry.Kind kind, UUID refId, String refNumber, String description,
                            BigDecimal debit, BigDecimal credit, BigDecimal balance) {
        static StatementLineDto of(StatementLine l) {
            LedgerEntry e = l.entry();
            return new StatementLineDto(e.id(), e.date(), e.kind(), e.refId(), e.refNumber(), e.description(), amount(e.debit()),
                    amount(e.credit()), amount(l.balance()));
        }
    }

    record AccountDto(UUID id, UUID ownerId, String ownerName, AccountKind kind, UUID refId, boolean linked, String code, String name,
                      String taxNumber, String phone, String email, Instant createdAt, long version, BigDecimal debit,
                      BigDecimal credit, BigDecimal balance, List<StatementLineDto> statement) {
        static AccountDto of(AccountService.Detail d) {
            Account a = d.account();
            return new AccountDto(a.id(), a.ownerId(), d.ownerName(), a.kind(), a.refId(), a.refId() != null, a.code(), a.name(),
                    a.taxNumber(), a.phone(), a.email(), a.createdAt(), a.version(), amount(d.debit()), amount(d.credit()),
                    amount(d.balance()), d.statement().stream().map(StatementLineDto::of).toList());
        }
    }

    /** @param accountCode cari zaten açıksa kodu, değilse null */
    record PartnerDto(UUID organizationId, AccountKind kind, String name, String accountCode) {
        static PartnerDto of(AccountService.Partner p) {
            return new PartnerDto(p.organization().id(), p.kind(), p.organization().name(),
                    p.accountOrNull() == null ? null : p.accountOrNull().code());
        }
    }

    record CreateAccountRequest(@NotNull AccountKind kind, @NotNull @Size(max = 200) String name, @Size(max = 11) String taxNumber,
                                @Size(max = 20) String phone, @Size(max = 200) String email) {
    }

    record UpdateAccountRequest(long version, @NotNull @Size(max = 200) String name, @Size(max = 11) String taxNumber,
                                @Size(max = 20) String phone, @Size(max = 200) String email) {
    }

    // --- fatura ---

    record InvoiceSummaryDto(UUID id, UUID ownerId, String ownerName, InvoiceType type, InvoiceStatus status, String number,
                             UUID accountId, String counterpartyName, SourceType sourceType, UUID sourceId, String sourceNumber,
                             boolean mirror, LocalDate issueDate, LocalDate dueDate, BigDecimal net, BigDecimal vat, BigDecimal gross,
                             BigDecimal open, PaymentStatus paymentStatus, boolean overdue, Instant createdAt) {
        static InvoiceSummaryDto of(InvoiceService.Listed l) {
            return of(l.summary(), l.ownerName(), l.overdue());
        }

        static InvoiceSummaryDto of(InvoiceRepository.Summary s, String ownerName, boolean overdue) {
            return new InvoiceSummaryDto(s.id(), s.ownerId(), ownerName, s.type(), s.status(), s.number(), s.accountId(),
                    s.counterpartyName(), s.sourceType(), s.sourceId(), s.sourceNumber(), s.mirror(), s.issueDate(), s.dueDate(),
                    amount(s.net()), amount(s.vat()), amount(s.gross()), amount(s.open()), s.paymentStatus(), overdue, s.createdAt());
        }
    }

    record InvoiceLineDto(UUID id, String code, String description, BigDecimal quantity, BigDecimal unitPrice, BigDecimal vatRate,
                          BigDecimal net, BigDecimal vat, BigDecimal gross, BigDecimal returnedQuantity, BigDecimal returnable) {
        static InvoiceLineDto of(InvoiceLine l) {
            return new InvoiceLineDto(l.id(), l.code(), l.description(), l.quantity(), l.unitPrice().amount(), l.vatRate(),
                    l.net().amount(), l.vat().amount(), l.gross().amount(), l.returnedQuantity(), l.returnable());
        }
    }

    record InvoicePaymentDto(UUID paymentId, String number, PaymentDirection direction, LocalDate date, PaymentMethod method,
                             BigDecimal amount) {
        static InvoicePaymentDto of(PaymentRepository.InvoicePayment p) {
            return new InvoicePaymentDto(p.paymentId(), p.number(), p.direction(), p.date(), p.method(), p.amount().amount());
        }
    }

    record InvoiceDto(UUID id, UUID ownerId, String ownerName, InvoiceType type, InvoiceStatus status, String number, UUID accountId,
                      String counterpartyName, String counterpartyTaxNumber, UUID counterpartyOrganizationId, SourceType sourceType,
                      UUID sourceId, String sourceNumber, boolean mirror, UUID counterpartInvoiceId, String counterpartNumber,
                      UUID originalInvoiceId, String originalNumber, LocalDate issueDate, int paymentTermDays, LocalDate dueDate,
                      String note, List<InvoiceLineDto> lines, BigDecimal net, BigDecimal vat, BigDecimal gross, BigDecimal paid,
                      BigDecimal returned, BigDecimal open, PaymentStatus paymentStatus, boolean overdue, Instant createdAt,
                      Instant issuedAt, long version, List<InvoiceSummaryDto> returns, List<InvoicePaymentDto> payments) {
        static InvoiceDto of(InvoiceService.View v) {
            Invoice i = v.invoice();
            return new InvoiceDto(i.id(), i.ownerId(), v.ownerName(), i.type(), i.status(), i.number(), i.counterparty().accountId(),
                    i.counterparty().name(), i.counterparty().taxNumber(), i.counterparty().organizationIdOrNull(), i.source().type(),
                    i.source().id(), i.source().number(), i.mirror(), i.counterpartInvoiceId(), i.counterpartNumber(),
                    i.originalInvoiceId(), i.originalNumber(), i.issueDate(), i.paymentTermDays(), i.dueDate(), i.note(),
                    i.lines().stream().map(InvoiceLineDto::of).toList(), i.net().amount(), i.vat().amount(), i.gross().amount(),
                    i.paid().amount(), i.returned().amount(), i.open().amount(), i.paymentStatus(), v.overdue(), i.createdAt(),
                    i.issuedAt(), i.version(), v.returns().stream().map(s -> InvoiceSummaryDto.of(s, v.ownerName(), false)).toList(),
                    v.payments().stream().map(InvoicePaymentDto::of).toList());
        }
    }

    record LineRequest(@Size(max = 40) String code, @NotNull @Size(max = 300) String description, @NotNull BigDecimal quantity,
                       @NotNull BigDecimal unitPrice, @NotNull BigDecimal vatRate) {
        InvoiceService.LineInput toInput() {
            return new InvoiceService.LineInput(code, description, quantity, unitPrice, vatRate);
        }
    }

    record CreateInvoiceRequest(@NotNull InvoiceType type, @NotNull UUID accountId, int paymentTermDays, @Size(max = 1000) String note,
                                @NotEmpty @Size(max = 200) List<@Valid LineRequest> lines) {
    }

    /** {@code accountId} ve {@code lines} verilmezse yalnızca vade ve not değişir (olaydan gelen taslakta da). */
    record UpdateInvoiceRequest(long version, UUID accountId, int paymentTermDays, @Size(max = 1000) String note,
                                @Size(max = 200) List<@Valid LineRequest> lines) {
    }

    record VersionRequest(long version) {
    }

    record ReturnLineRequest(@NotNull UUID lineId, @NotNull BigDecimal quantity) {
    }

    record ReturnRequest(long version, @Size(max = 1000) String note, @NotEmpty List<@Valid ReturnLineRequest> lines) {
    }

    // --- tahsilat / ödeme ---

    record PaymentSummaryDto(UUID id, UUID ownerId, String ownerName, PaymentDirection direction, String number, UUID accountId,
                             String accountName, LocalDate date, BigDecimal amount, BigDecimal allocated, PaymentMethod method,
                             String note) {
        static PaymentSummaryDto of(PaymentService.Listed l) {
            var s = l.summary();
            return new PaymentSummaryDto(s.id(), s.ownerId(), l.ownerName(), s.direction(), s.number(), s.accountId(), s.accountName(),
                    s.date(), Dtos.amount(s.amount()), Dtos.amount(s.allocated()), s.method(), s.note());
        }
    }

    record AllocationDto(UUID invoiceId, String invoiceNumber, BigDecimal amount) {
    }

    record PaymentDto(UUID id, UUID ownerId, String ownerName, PaymentDirection direction, String number, UUID accountId,
                      String accountName, LocalDate date, BigDecimal amount, BigDecimal allocated, BigDecimal unallocated,
                      PaymentMethod method, String note, List<AllocationDto> allocations, Instant createdAt) {
        static PaymentDto of(PaymentService.View v) {
            Payment p = v.payment();
            return new PaymentDto(p.id(), p.ownerId(), v.ownerName(), p.direction(), p.number(), p.accountId(), v.account().name(),
                    p.date(), p.amount().amount(), p.allocated().amount(), p.unallocated().amount(), p.method(), p.note(),
                    p.allocations().stream().map(a -> new AllocationDto(a.invoiceId(), a.invoiceNumber(), a.amount().amount())).toList(),
                    p.createdAt());
        }
    }

    record AllocationRequest(@NotNull UUID invoiceId, @NotNull BigDecimal amount) {
    }

    record CreatePaymentRequest(@NotNull PaymentDirection direction, @NotNull UUID accountId, @NotNull LocalDate date,
                                @NotNull BigDecimal amount, @NotNull PaymentMethod method, @Size(max = 500) String note,
                                @Size(max = 100) List<@Valid AllocationRequest> allocations) {
    }
}
