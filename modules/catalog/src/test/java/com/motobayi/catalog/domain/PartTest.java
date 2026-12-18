package com.motobayi.catalog.domain;

import com.motobayi.catalog.domain.Part.PartDetails;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PartTest {

    static final UUID DISTRIBUTOR = UUID.randomUUID();
    static final UUID GROUP = UUID.randomUUID();
    static final UUID MODEL = UUID.randomUUID();

    static PartDetails details(Money price, String vat, boolean universal, Set<UUID> models) {
        return new PartDetails("Ön fren balatası", GROUP, Unit.SET, price, new BigDecimal(vat), universal, models, true);
    }

    @Test
    void createsModelSpecificPartAndNormalizesCode() {
        Part part = Part.create(DISTRIBUTOR, " kr-frn-001 ", details(Money.tl("450"), "20", false, Set.of(MODEL)));

        assertThat(part.code()).isEqualTo("KR-FRN-001");
        assertThat(part.fits(MODEL)).isTrue();
        assertThat(part.fits(UUID.randomUUID())).isFalse();
        assertThat(part.priceWithVat()).isEqualTo(Money.tl("540"));
    }

    @Test
    void universalPartFitsEveryModelAndIgnoresFitmentList() {
        Part oil = Part.create(DISTRIBUTOR, "YAG-10W40", details(Money.tl("380"), "20", true, Set.of(MODEL)));

        assertThat(oil.fits(UUID.randomUUID())).isTrue();
        assertThat(oil.fitModelIds()).isEmpty();
    }

    @Test
    void nonUniversalPartNeedsAtLeastOneModel() {
        assertThatThrownBy(() -> Part.create(DISTRIBUTOR, "X1", details(Money.tl("1"), "20", false, Set.of())))
                .isInstanceOf(DomainException.class)
                .extracting("code").isEqualTo("part.fitment-required");
    }

    @Test
    void rejectsUnknownVatRateAndNegativePrice() {
        assertThatThrownBy(() -> Part.create(DISTRIBUTOR, "X1", details(Money.tl("1"), "18", true, Set.of())))
                .extracting("code").isEqualTo("part.invalid-vat-rate");
        assertThatThrownBy(() -> Part.create(DISTRIBUTOR, "X1", details(Money.tl("-1"), "20", true, Set.of())))
                .extracting("code").isEqualTo("part.invalid-price");
    }

    @Test
    void rejectsInvalidCode() {
        assertThatThrownBy(() -> Part.create(DISTRIBUTOR, "bad code!", details(Money.tl("1"), "20", true, Set.of())))
                .extracting("code").isEqualTo("part.invalid-code");
    }
}
