package com.motobayi.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Para tutarını para birimiyle birlikte taşıyan değişmez (immutable) değer nesnesi.
 *
 * <p>Neden {@code BigDecimal} tek başına değil? Çünkü "100" TL mi EUR mu belli değildir ve
 * farklı para birimlerini toplamak sessizce yanlış sonuç üretir. Bu sınıf iki kuralı zorlar:
 * <ul>
 *   <li>Farklı para birimleri toplanamaz/çıkarılamaz (hata fırlatır).</li>
 *   <li>Ölçek her zaman para biriminin kuruş hanesine (TRY için 2) yuvarlanır, HALF_UP ile.</li>
 * </ul>
 */
public final class Money implements Comparable<Money> {

    public static final Currency TRY = Currency.getInstance("TRY");

    private final BigDecimal amount;
    private final Currency currency;

    private Money(BigDecimal amount, Currency currency) {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        this.currency = currency;
        this.amount = amount.setScale(currency.getDefaultFractionDigits(), RoundingMode.HALF_UP);
    }

    public static Money of(BigDecimal amount, Currency currency) {
        return new Money(amount, currency);
    }

    public static Money of(String amount, String currencyCode) {
        return new Money(new BigDecimal(amount), Currency.getInstance(currencyCode));
    }

    public static Money tl(String amount) {
        return new Money(new BigDecimal(amount), TRY);
    }

    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    public Money times(BigDecimal factor) {
        return new Money(amount.multiply(factor), currency);
    }

    /** Yüzde uygular. Örn. KDV: {@code net.percentage(new BigDecimal("20"))}. */
    public Money percentage(BigDecimal percent) {
        return new Money(amount.multiply(percent).divide(BigDecimal.valueOf(100)), currency);
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public BigDecimal amount() {
        return amount;
    }

    public Currency currency() {
        return currency;
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new DomainException("money.currency-mismatch",
                    "Farklı para birimleri birlikte işlenemez: %s / %s".formatted(currency, other.currency));
        }
    }

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount);
    }

    @Override
    public boolean equals(Object o) {
        // BigDecimal.equals ölçeği de karşılaştırır (1.0 != 1.00); ölçeği constructor'da sabitlediğimiz için güvenli.
        return o instanceof Money m && amount.equals(m.amount) && currency.equals(m.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount, currency);
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + currency.getCurrencyCode();
    }
}
