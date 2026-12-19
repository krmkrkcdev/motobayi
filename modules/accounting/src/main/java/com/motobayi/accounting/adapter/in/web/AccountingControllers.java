package com.motobayi.accounting.adapter.in.web;

import com.motobayi.accounting.adapter.in.web.Dtos.*;
import com.motobayi.accounting.application.AccountService;
import com.motobayi.accounting.application.InvoiceService;
import com.motobayi.accounting.application.PaymentService;
import com.motobayi.accounting.domain.AccountKind;
import com.motobayi.accounting.domain.AccountingScope;
import com.motobayi.accounting.domain.InvoiceStatus;
import com.motobayi.accounting.domain.InvoiceType;
import com.motobayi.accounting.domain.PaymentDirection;
import com.motobayi.accounting.domain.PaymentStatus;
import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.api.CurrentUserProvider;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Muhasebe uç noktaları. Yetki üç sayfadan gelir (ACCOUNTING_ACCOUNTS, ACCOUNTING_INVOICES, ACCOUNTING_PAYMENTS:
 * VIEW okur, EDIT yazar); kayıt sahipliği (yalnızca kendi defteri) servis katmanında.
 */
final class AccountingControllers {

    private AccountingControllers() {
    }

    static AccountingScope scope(CurrentUser u) {
        return new AccountingScope(u.organizationType(), u.organizationId());
    }

    @RestController
    @RequestMapping("/api/v1/accounting/accounts")
    static class Accounts {

        private final AccountService accounts;
        private final CurrentUserProvider currentUser;

        Accounts(AccountService accounts, CurrentUserProvider currentUser) {
            this.accounts = accounts;
            this.currentUser = currentUser;
        }

        @GetMapping
        @PreAuthorize("hasAuthority('ACCOUNTING_ACCOUNTS:VIEW')")
        PageResponse<AccountSummaryDto> list(@RequestParam(required = false) AccountKind kind, @RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "false") boolean withBalance,
                                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
            return PageResponse.of(accounts.list(scope(currentUser.current()), kind, q, withBalance, new PageQuery(page, size)),
                    AccountSummaryDto::of);
        }

        @GetMapping("/{id}")
        @PreAuthorize("hasAuthority('ACCOUNTING_ACCOUNTS:VIEW')")
        AccountDto get(@PathVariable UUID id) {
            return AccountDto.of(accounts.get(scope(currentUser.current()), id));
        }

        @PostMapping
        @ResponseStatus(HttpStatus.CREATED)
        @PreAuthorize("hasAuthority('ACCOUNTING_ACCOUNTS:EDIT')")
        AccountDto create(@Valid @RequestBody CreateAccountRequest r) {
            return AccountDto.of(accounts.create(scope(currentUser.current()), r.kind(), r.name(), r.taxNumber(), r.phone(), r.email()));
        }

        /** Yeni cari formu: platformda kayıtlı, cari açılabilecek bayi ve distribütörler. */
        @GetMapping("/organizations")
        @PreAuthorize("hasAuthority('ACCOUNTING_ACCOUNTS:EDIT')")
        List<PartnerDto> organizations() {
            return accounts.partners(scope(currentUser.current())).stream().map(PartnerDto::of).toList();
        }

        @PostMapping("/organizations/{organizationId}")
        @ResponseStatus(HttpStatus.CREATED)
        @PreAuthorize("hasAuthority('ACCOUNTING_ACCOUNTS:EDIT')")
        AccountDto openForOrganization(@PathVariable UUID organizationId) {
            return AccountDto.of(accounts.openForOrganization(scope(currentUser.current()), organizationId));
        }

        @PutMapping("/{id}")
        @PreAuthorize("hasAuthority('ACCOUNTING_ACCOUNTS:EDIT')")
        AccountDto update(@PathVariable UUID id, @Valid @RequestBody UpdateAccountRequest r) {
            return AccountDto.of(accounts.update(scope(currentUser.current()), id, r.version(), r.name(), r.taxNumber(), r.phone(),
                    r.email()));
        }
    }

    @RestController
    @RequestMapping("/api/v1/accounting/invoices")
    static class Invoices {

        private final InvoiceService invoices;
        private final CurrentUserProvider currentUser;

        Invoices(InvoiceService invoices, CurrentUserProvider currentUser) {
            this.invoices = invoices;
            this.currentUser = currentUser;
        }

        @GetMapping
        @PreAuthorize("hasAuthority('ACCOUNTING_INVOICES:VIEW')")
        PageResponse<InvoiceSummaryDto> list(@RequestParam(required = false) List<InvoiceType> type,
                                             @RequestParam(required = false) List<InvoiceStatus> status,
                                             @RequestParam(required = false) PaymentStatus paymentStatus,
                                             @RequestParam(required = false) UUID accountId, @RequestParam(required = false) UUID sourceId,
                                             @RequestParam(required = false) String q, @RequestParam(defaultValue = "false") boolean overdue,
                                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
            var filter = new InvoiceService.Filter(type == null ? List.of() : type, status == null ? List.of() : status, paymentStatus,
                    accountId, sourceId, q, overdue);
            return PageResponse.of(invoices.list(scope(currentUser.current()), filter, new PageQuery(page, size)), InvoiceSummaryDto::of);
        }

        @GetMapping("/{id}")
        @PreAuthorize("hasAuthority('ACCOUNTING_INVOICES:VIEW')")
        InvoiceDto get(@PathVariable UUID id) {
            return InvoiceDto.of(invoices.get(scope(currentUser.current()), id));
        }

        @PostMapping
        @ResponseStatus(HttpStatus.CREATED)
        @PreAuthorize("hasAuthority('ACCOUNTING_INVOICES:EDIT')")
        InvoiceDto create(@Valid @RequestBody CreateInvoiceRequest r) {
            CurrentUser u = currentUser.current();
            return InvoiceDto.of(invoices.create(scope(u), u.userId(), r.type(), r.accountId(),
                    r.lines().stream().map(LineRequest::toInput).toList(), r.paymentTermDays(), r.note()));
        }

        @PutMapping("/{id}")
        @PreAuthorize("hasAuthority('ACCOUNTING_INVOICES:EDIT')")
        InvoiceDto update(@PathVariable UUID id, @Valid @RequestBody UpdateInvoiceRequest r) {
            return InvoiceDto.of(invoices.update(scope(currentUser.current()), id, r.version(), r.accountId(),
                    r.lines() == null ? null : r.lines().stream().map(LineRequest::toInput).toList(), r.paymentTermDays(), r.note()));
        }

        @DeleteMapping("/{id}")
        @ResponseStatus(HttpStatus.NO_CONTENT)
        @PreAuthorize("hasAuthority('ACCOUNTING_INVOICES:EDIT')")
        void delete(@PathVariable UUID id, @RequestParam long version) {
            invoices.delete(scope(currentUser.current()), id, version);
        }

        @PostMapping("/{id}/issue")
        @PreAuthorize("hasAuthority('ACCOUNTING_INVOICES:EDIT')")
        InvoiceDto issue(@PathVariable UUID id, @RequestBody VersionRequest r) {
            CurrentUser u = currentUser.current();
            return InvoiceDto.of(invoices.issue(scope(u), u.userId(), id, r.version()));
        }

        @PostMapping("/{id}/returns")
        @ResponseStatus(HttpStatus.CREATED)
        @PreAuthorize("hasAuthority('ACCOUNTING_INVOICES:EDIT')")
        InvoiceDto createReturn(@PathVariable UUID id, @Valid @RequestBody ReturnRequest r) {
            CurrentUser u = currentUser.current();
            Map<UUID, BigDecimal> quantities = r.lines().stream()
                    .collect(Collectors.toMap(ReturnLineRequest::lineId, ReturnLineRequest::quantity, BigDecimal::add));
            return InvoiceDto.of(invoices.createReturn(scope(u), u.userId(), id, r.version(), quantities, r.note()));
        }
    }

    @RestController
    @RequestMapping("/api/v1/accounting/payments")
    static class Payments {

        private final PaymentService payments;
        private final InvoiceService invoices;
        private final CurrentUserProvider currentUser;

        Payments(PaymentService payments, InvoiceService invoices, CurrentUserProvider currentUser) {
            this.payments = payments;
            this.invoices = invoices;
            this.currentUser = currentUser;
        }

        @GetMapping
        @PreAuthorize("hasAuthority('ACCOUNTING_PAYMENTS:VIEW')")
        PageResponse<PaymentSummaryDto> list(@RequestParam(required = false) PaymentDirection direction,
                                             @RequestParam(required = false) UUID accountId, @RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
            return PageResponse.of(payments.list(scope(currentUser.current()), direction, accountId, q, new PageQuery(page, size)),
                    PaymentSummaryDto::of);
        }

        @GetMapping("/{id}")
        @PreAuthorize("hasAuthority('ACCOUNTING_PAYMENTS:VIEW')")
        PaymentDto get(@PathVariable UUID id) {
            return PaymentDto.of(payments.get(scope(currentUser.current()), id));
        }

        /** Tahsilat/ödeme formu: carinin bu yöndeki açık faturaları (eskiden yeniye). */
        @GetMapping("/open-invoices")
        @PreAuthorize("hasAuthority('ACCOUNTING_PAYMENTS:VIEW')")
        List<InvoiceSummaryDto> openInvoices(@RequestParam UUID accountId, @RequestParam PaymentDirection direction) {
            return invoices.open(scope(currentUser.current()), accountId, direction).stream()
                    .map(s -> InvoiceSummaryDto.of(s, null, false)).toList();
        }

        @PostMapping
        @ResponseStatus(HttpStatus.CREATED)
        @PreAuthorize("hasAuthority('ACCOUNTING_PAYMENTS:EDIT')")
        PaymentDto create(@Valid @RequestBody CreatePaymentRequest r) {
            CurrentUser u = currentUser.current();
            List<PaymentService.AllocationInput> allocations = r.allocations() == null ? List.of()
                    : r.allocations().stream().map(a -> new PaymentService.AllocationInput(a.invoiceId(), a.amount())).toList();
            return PaymentDto.of(payments.create(scope(u), u.userId(), r.direction(), r.accountId(), r.date(), r.amount(), r.method(),
                    r.note(), allocations));
        }
    }
}
