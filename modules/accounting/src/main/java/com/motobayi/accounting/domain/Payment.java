package com.motobayi.accounting.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Tahsilat ya da ödeme. Tutar bir ya da birkaç faturaya dağıtılabilir (kullanıcı kararı: faturaya bağlı kapama);
 * dağıtılmayan kısım carinin avansı olarak bakiyede kalır. Kayıt değişmez.
 */
public record Payment(UUID id, UUID ownerId, PaymentDirection direction, String number, UUID accountId, LocalDate date,
                      Money amount, PaymentMethod method, String note, List<Allocation> allocations, UUID createdBy,
                      Instant createdAt) {

    /** Faturaya düşen pay. */
    public record Allocation(UUID invoiceId, String invoiceNumber, Money amount) {
    }

    public Payment {
        Objects.requireNonNull(id);
        Objects.requireNonNull(direction);
        allocations = List.copyOf(allocations);
    }

    public static Payment record(UUID ownerId, PaymentDirection direction, String number, UUID accountId, LocalDate date,
                                 Money amount, PaymentMethod method, String note, List<Allocation> allocations, UUID createdBy,
                                 LocalDate today, Instant now) {
        if (amount == null || amount.isNegative() || amount.isZero()) {
            throw new DomainException("payment.invalid-amount", "Tutar sıfırdan büyük olmalı");
        }
        if (date == null || date.isAfter(today)) {
            throw new DomainException("payment.future-date", "Tahsilat/ödeme tarihi ileri bir gün olamaz");
        }
        Objects.requireNonNull(method);
        Set<UUID> seen = new HashSet<>();
        Money allocated = Money.zero(amount.currency());
        for (Allocation a : allocations) {
            if (!seen.add(a.invoiceId())) {
                throw new DomainException("payment.duplicate-invoice", "Aynı fatura iki kez seçilemez");
            }
            if (a.amount().isNegative() || a.amount().isZero()) {
                throw new DomainException("payment.invalid-amount", "Dağıtılan tutar sıfırdan büyük olmalı");
            }
            allocated = allocated.plus(a.amount());
        }
        if (allocated.compareTo(amount) > 0) {
            throw new DomainException("payment.allocation-exceeds", "Faturalara dağıtılan toplam, tutardan büyük olamaz");
        }
        return new Payment(UUID.randomUUID(), ownerId, direction, number, accountId, date, amount, method,
                note == null || note.isBlank() ? null : note.trim(), allocations, createdBy, now);
    }

    public Money allocated() {
        return allocations.stream().map(Allocation::amount).reduce(Money.zero(amount.currency()), Money::plus);
    }

    /** Faturaya dağıtılmayan, carinin avansı olarak kalan kısım. */
    public Money unallocated() {
        return amount.minus(allocated());
    }
}
