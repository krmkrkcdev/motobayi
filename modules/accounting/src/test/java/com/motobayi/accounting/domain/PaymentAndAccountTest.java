package com.motobayi.accounting.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentAndAccountTest {

    static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");
    static final LocalDate TODAY = LocalDate.parse("2026-12-19");

    @Test
    void unallocatedPartStaysAsAdvance() {
        Payment p = payment("1000", new Payment.Allocation(UUID.randomUUID(), "SF-1", Money.tl("600")));
        assertThat(p.allocated()).isEqualTo(Money.tl("600"));
        assertThat(p.unallocated()).isEqualTo(Money.tl("400"));
        LedgerEntry e = LedgerEntry.forPayment(p, NOW);
        assertThat(e.credit()).isEqualTo(Money.tl("1000"));   // tahsilat karşı tarafın borcunu düşürür
    }

    @Test
    void allocationsCannotExceedAmountOrRepeatAnInvoice() {
        UUID invoice = UUID.randomUUID();
        assertThatThrownBy(() -> payment("100", new Payment.Allocation(invoice, "SF-1", Money.tl("100.01"))))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("payment.allocation-exceeds");
        assertThatThrownBy(() -> payment("100", new Payment.Allocation(invoice, "SF-1", Money.tl("10")),
                new Payment.Allocation(invoice, "SF-1", Money.tl("10"))))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("payment.duplicate-invoice");
        assertThatThrownBy(() -> payment("0")).extracting(e -> ((DomainException) e).code()).isEqualTo("payment.invalid-amount");
        assertThatThrownBy(() -> Payment.record(UUID.randomUUID(), PaymentDirection.RECEIPT, "TH-1", UUID.randomUUID(), TODAY.plusDays(1),
                Money.tl("1"), PaymentMethod.CASH, null, List.of(), null, TODAY, NOW))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("payment.future-date");
    }

    @Test
    void everyKindCanBeOpenedManuallyAndLinkedOnesAreReadOnly() {
        for (AccountKind kind : AccountKind.values()) {
            Account manual = Account.manual(UUID.randomUUID(), kind, "CR-1", "X", null, null, null, NOW);
            assertThat(manual.refId()).isNull();   // bağlı değil: düzenlenebilir, faturası aynalanmaz
            assertThat(manual.update("Y", null, null, null).name()).isEqualTo("Y");
        }
        Account linked = Account.linked(UUID.randomUUID(), AccountKind.CUSTOMER, UUID.randomUUID(), "CR-2", "Ahmet  Demir", null,
                null, null, NOW);
        assertThat(linked.name()).isEqualTo("Ahmet Demir");
        assertThatThrownBy(() -> linked.update("Başka", null, null, null)).extracting(e -> ((DomainException) e).code())
                .isEqualTo("account.linked-readonly");
        assertThatThrownBy(() -> Account.manual(UUID.randomUUID(), AccountKind.SUPPLIER, "CR-3", "Yağcı", "123", null, null, NOW))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("account.invalid-tax-number");
    }

    private static Payment payment(String amount, Payment.Allocation... allocations) {
        return Payment.record(UUID.randomUUID(), PaymentDirection.RECEIPT, "TH-1", UUID.randomUUID(), TODAY, Money.tl(amount),
                PaymentMethod.CASH, null, List.of(allocations), null, TODAY, NOW);
    }
}
