package com.motobayi.shared.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void scalesToCurrencyFractionDigitsUsingHalfUp() {
        assertThat(Money.tl("10.005").amount()).isEqualByComparingTo("10.01");
        assertThat(Money.tl("10").toString()).isEqualTo("10.00 TRY");
    }

    @Test
    void addsAndSubtractsSameCurrency() {
        assertThat(Money.tl("100.50").plus(Money.tl("0.50"))).isEqualTo(Money.tl("101"));
        assertThat(Money.tl("100").minus(Money.tl("150")).isNegative()).isTrue();
    }

    @Test
    void calculatesVatPercentage() {
        assertThat(Money.tl("199.99").percentage(new BigDecimal("20"))).isEqualTo(Money.tl("40.00"));
    }

    @Test
    void rejectsMixingCurrencies() {
        assertThatThrownBy(() -> Money.tl("1").plus(Money.of("1", "EUR")))
                .isInstanceOf(DomainException.class)
                .extracting("code").isEqualTo("money.currency-mismatch");
    }
}
