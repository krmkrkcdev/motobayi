package com.motobayi.catalog.domain;

import com.motobayi.catalog.domain.WarrantyDecision.Reason;
import com.motobayi.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WarrantyRuleTest {

    static final UUID MODEL = UUID.randomUUID();
    static final UUID BATTERY = UUID.randomUUID();
    static final LocalDate SOLD = LocalDate.of(2025, 3, 15);

    final WarrantyRule base = WarrantyRule.create(MODEL, null, 24, 20_000);
    final WarrantyRule battery = WarrantyRule.create(MODEL, BATTERY, 6, null);

    @Test
    void coveredWithinTimeAndKm() {
        WarrantyDecision d = base.evaluate(SOLD, LocalDate.of(2026, 12, 19), 15_000);

        assertThat(d.covered()).isTrue();
        assertThat(d.expiresOn()).isEqualTo(LocalDate.of(2027, 3, 15));
    }

    @Test
    void lastDayIsStillCovered() {
        assertThat(base.evaluate(SOLD, LocalDate.of(2027, 3, 15), 100).covered()).isTrue();
        assertThat(base.evaluate(SOLD, LocalDate.of(2027, 3, 16), 100).reason()).isEqualTo(Reason.TIME_EXPIRED);
    }

    @Test
    void kmLimitEndsWarrantyEvenIfTimeRemains() {
        assertThat(base.evaluate(SOLD, LocalDate.of(2025, 9, 1), 20_001).reason()).isEqualTo(Reason.KM_EXCEEDED);
    }

    @Test
    void partGroupRuleOverridesModelRule() {
        var rules = List.of(base, battery);

        assertThat(WarrantyRule.resolve(rules, BATTERY)).contains(battery);
        assertThat(WarrantyRule.resolve(rules, UUID.randomUUID())).contains(base);
        assertThat(WarrantyRule.resolve(rules, null)).contains(base);
    }

    @Test
    void unlimitedKmRuleIgnoresMileage() {
        assertThat(battery.evaluate(SOLD, LocalDate.of(2025, 8, 1), 999_999).covered()).isTrue();
        assertThat(battery.evaluate(SOLD, LocalDate.of(2025, 10, 1), 10).reason()).isEqualTo(Reason.TIME_EXPIRED);
    }

    @Test
    void serviceBeforeSaleIsInvalid() {
        assertThatThrownBy(() -> base.evaluate(SOLD, SOLD.minusDays(1), 0))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void validatesTerms() {
        assertThatThrownBy(() -> WarrantyRule.create(MODEL, null, 0, null))
                .extracting("code").isEqualTo("warranty-rule.invalid-months");
    }
}
