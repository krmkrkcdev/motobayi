package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LaborTest {

    static final UUID DISTRIBUTOR = UUID.randomUUID();
    static final UUID DEALER = UUID.randomUUID();

    @Test
    void modelSpecificHoursOverrideDefault() {
        UUID scooter = UUID.randomUUID();
        UUID adventure = UUID.randomUUID();
        LaborOperation op = LaborOperation.create(DISTRIBUTOR, "FREN-ON", "Ön balata değişimi", new BigDecimal("0.5"));
        op.update(op.name(), op.defaultHours(), Map.of(adventure, new BigDecimal("1.2")), true);

        assertThat(op.hoursFor(scooter)).isEqualByComparingTo("0.5");
        assertThat(op.hoursFor(adventure)).isEqualByComparingTo("1.2");
    }

    @Test
    void rejectsNonPositiveHours() {
        assertThatThrownBy(() -> LaborOperation.create(DISTRIBUTOR, "X", "X", BigDecimal.ZERO))
                .isInstanceOf(DomainException.class)
                .extracting("code").isEqualTo("labor.invalid-hours");
    }

    @Test
    void dealerSpecificRateWinsOverDefault() {
        var rates = List.of(
                LaborRate.create(DISTRIBUTOR, null, Money.tl("800"), LocalDate.of(2026, 1, 1)),
                LaborRate.create(DISTRIBUTOR, DEALER, Money.tl("950"), LocalDate.of(2026, 1, 1)));

        assertThat(LaborRate.effective(rates, DEALER, LocalDate.of(2026, 6, 1)))
                .map(LaborRate::hourlyRate).contains(Money.tl("950"));
        assertThat(LaborRate.effective(rates, UUID.randomUUID(), LocalDate.of(2026, 6, 1)))
                .map(LaborRate::hourlyRate).contains(Money.tl("800"));
    }

    @Test
    void newestRateInEffectOnTheDateIsUsed() {
        var rates = List.of(
                LaborRate.create(DISTRIBUTOR, null, Money.tl("700"), LocalDate.of(2025, 1, 1)),
                LaborRate.create(DISTRIBUTOR, null, Money.tl("800"), LocalDate.of(2026, 1, 1)),
                LaborRate.create(DISTRIBUTOR, null, Money.tl("900"), LocalDate.of(2027, 1, 1)));

        assertThat(LaborRate.effective(rates, DEALER, LocalDate.of(2026, 12, 19)))
                .map(LaborRate::hourlyRate).contains(Money.tl("800"));
        assertThat(LaborRate.effective(rates, DEALER, LocalDate.of(2024, 12, 31))).isEmpty();
    }

    @Test
    void futureDealerRateDoesNotHideCurrentDefault() {
        var rates = List.of(
                LaborRate.create(DISTRIBUTOR, null, Money.tl("800"), LocalDate.of(2026, 1, 1)),
                LaborRate.create(DISTRIBUTOR, DEALER, Money.tl("950"), LocalDate.of(2027, 1, 1)));

        assertThat(LaborRate.effective(rates, DEALER, LocalDate.of(2026, 12, 19)))
                .map(LaborRate::hourlyRate).contains(Money.tl("800"));
    }
}
