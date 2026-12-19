package com.motobayi.warranty.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WarrantyClaimTest {

    static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
    static final LocalDate TODAY = LocalDate.of(2026, 12, 18);
    static final UUID DEALER_USER = UUID.randomUUID();
    static final UUID DISTRIBUTOR_USER = UUID.randomUUID();

    // işçilik 1,5 saat × 800 = 1.200 (KDV %20); parça 2 × 350 = 700 (KDV %20)
    final ClaimLine labor = line(ClaimLine.Type.LABOR, "AMORTISOR", "1.5", "800.00");
    final ClaimLine part = line(ClaimLine.Type.PART, "RZ-KECE-01", "2", "350.00");

    @Test
    void draftNeedsWarrantyLinesAndTotalsClaimedAmount() {
        assertThatThrownBy(() -> draft(List.of())).extracting("code").isEqualTo("claim.no-lines");

        WarrantyClaim c = draft(List.of(labor, part));
        assertThat(c.status()).isEqualTo(ClaimStatus.DRAFT);
        assertThat(c.claimedNet()).isEqualTo(Money.tl("1900.00"));
        assertThat(c.claimedVat()).isEqualTo(Money.tl("380.00"));
        assertThat(c.approvedNet()).isNull();
        assertThat(c.history()).extracting(ClaimEvent::action).containsExactly(ClaimEvent.Action.CREATED);
    }

    @Test
    void cannotSubmitAfterDeadline() {
        WarrantyClaim c = draft(List.of(labor));
        assertThat(c.expired(TODAY.plusDays(30))).isFalse();
        assertThat(c.expired(TODAY.plusDays(31))).isTrue();
        assertThatThrownBy(() -> c.submit(DEALER_USER, "Bayi", null, TODAY.plusDays(31), NOW))
                .extracting("code").isEqualTo("claim.deadline-passed");

        c.submit(DEALER_USER, "Bayi", "  ", TODAY.plusDays(30), NOW);
        assertThat(c.status()).isEqualTo(ClaimStatus.SUBMITTED);
        assertThat(c.history().getLast().note()).isNull();
        assertThatThrownBy(() -> c.submit(DEALER_USER, "Bayi", null, TODAY, NOW)).extracting("code").isEqualTo("claim.not-draft");
    }

    @Test
    void infoRequestGoesBackToDealerAndAnswerReturnsIt() {
        WarrantyClaim c = submitted(labor);
        assertThatThrownBy(() -> c.requestInfo(DISTRIBUTOR_USER, "Distribütör", " ", NOW)).extracting("code")
                .isEqualTo("claim.question-required");
        c.requestInfo(DISTRIBUTOR_USER, "Distribütör", "Keçenin yakın çekim fotoğrafı?", NOW);
        assertThat(c.status()).isEqualTo(ClaimStatus.INFO_REQUESTED);

        // Soru açıkken karar verilemez.
        assertThatThrownBy(() -> c.decide(Map.of(labor.id(), approve()), DISTRIBUTOR_USER, "D", null, NOW))
                .extracting("code").isEqualTo("claim.not-awaiting-decision");

        c.respond(DEALER_USER, "Bayi", "Fotoğraf iş emrine eklendi", NOW);
        assertThat(c.status()).isEqualTo(ClaimStatus.SUBMITTED);
        assertThat(c.history()).extracting(ClaimEvent::action).containsExactly(ClaimEvent.Action.CREATED,
                ClaimEvent.Action.SUBMITTED, ClaimEvent.Action.INFO_REQUESTED, ClaimEvent.Action.RESPONDED);
    }

    @Test
    void outcomeFollowsLineDecisions() {
        WarrantyClaim all = submitted(labor, part);
        all.decide(Map.of(labor.id(), approve(), part.id(), approve()), DISTRIBUTOR_USER, "D", null, NOW);
        assertThat(all.status()).isEqualTo(ClaimStatus.APPROVED);
        assertThat(all.approvedNet()).isEqualTo(Money.tl("1900.00"));

        WarrantyClaim none = submitted(labor, part);
        none.decide(Map.of(labor.id(), reject(), part.id(), reject()), DISTRIBUTOR_USER, "D", null, NOW);
        assertThat(none.status()).isEqualTo(ClaimStatus.REJECTED);
        assertThat(none.approvedNet()).isEqualTo(Money.tl("0.00"));

        WarrantyClaim mixed = submitted(labor, part);
        mixed.decide(Map.of(labor.id(), new LineDecisionInput(ClaimLine.Decision.PARTIAL, new BigDecimal("800"), "Süre 1 saat kabul"),
                part.id(), reject()), DISTRIBUTOR_USER, "D", "Keçe kullanıcı hatası", NOW);
        assertThat(mixed.status()).isEqualTo(ClaimStatus.PARTIALLY_APPROVED);
        assertThat(mixed.approvedNet()).isEqualTo(Money.tl("800.00"));
        assertThat(mixed.approvedVat()).isEqualTo(Money.tl("160.00"));
        assertThat(mixed.decidedAt()).isEqualTo(NOW);
    }

    @Test
    void partialAndRejectionNeedReasonAndValidAmount() {
        WarrantyClaim c = submitted(labor);
        assertThatThrownBy(() -> c.decide(Map.of(labor.id(), new LineDecisionInput(ClaimLine.Decision.REJECTED, null, null)),
                DISTRIBUTOR_USER, "D", null, NOW)).extracting("code").isEqualTo("claim.decision-note-required");
        assertThatThrownBy(() -> c.decide(Map.of(labor.id(), new LineDecisionInput(ClaimLine.Decision.PARTIAL, null, "x")),
                DISTRIBUTOR_USER, "D", null, NOW)).extracting("code").isEqualTo("claim.partial-amount-required");
        for (String amount : List.of("0", "1200", "1500", "-5")) {
            assertThatThrownBy(() -> c.decide(Map.of(labor.id(), new LineDecisionInput(ClaimLine.Decision.PARTIAL, new BigDecimal(amount), "x")),
                    DISTRIBUTOR_USER, "D", null, NOW)).extracting("code").isEqualTo("claim.partial-amount-invalid");
        }
        assertThat(c.status()).isEqualTo(ClaimStatus.SUBMITTED);
    }

    @Test
    void everyLineNeedsExactlyOneDecision() {
        WarrantyClaim c = submitted(labor, part);
        assertThatThrownBy(() -> c.decide(Map.of(labor.id(), approve()), DISTRIBUTOR_USER, "D", null, NOW))
                .extracting("code").isEqualTo("claim.decision-incomplete");
        assertThatThrownBy(() -> c.decide(Map.of(labor.id(), approve(), part.id(), approve(), UUID.randomUUID(), approve()),
                DISTRIBUTOR_USER, "D", null, NOW)).extracting("code").isEqualTo("claim.decision-incomplete");
    }

    @Test
    void decidedClaimIsFinal() {
        WarrantyClaim c = submitted(labor);
        c.decide(Map.of(labor.id(), approve()), DISTRIBUTOR_USER, "D", null, NOW);
        assertThatThrownBy(() -> c.decide(Map.of(labor.id(), reject()), DISTRIBUTOR_USER, "D", null, NOW))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> c.requestInfo(DISTRIBUTOR_USER, "D", "?", NOW)).isInstanceOf(DomainException.class);
    }

    // --- yardımcılar ---

    private static LineDecisionInput approve() {
        return new LineDecisionInput(ClaimLine.Decision.APPROVED, null, null);
    }

    private static LineDecisionInput reject() {
        return new LineDecisionInput(ClaimLine.Decision.REJECTED, null, "Kapsam dışı");
    }

    private WarrantyClaim submitted(ClaimLine... lines) {
        WarrantyClaim c = draft(List.of(lines));
        c.submit(DEALER_USER, "Bayi", null, TODAY, NOW);
        return c;
    }

    private static WarrantyClaim draft(List<ClaimLine> lines) {
        var source = new WarrantyClaim.Source(UUID.randomUUID(), "IE-2026-000001", UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "NRZR100C0SA000185", UUID.randomUUID(), LocalDate.of(2025, 9, 5), 8_100, "Yağ sızıntısı",
                "Keçe", NOW);
        return WarrantyClaim.draft("GB-2026-000001", source, lines, TODAY.plusDays(30), NOW);
    }

    private static ClaimLine line(ClaimLine.Type type, String code, String qty, String price) {
        return new ClaimLine(UUID.randomUUID(), UUID.randomUUID(), type, code, code, new BigDecimal(qty), Money.tl(price),
                new BigDecimal("20"), null, new Coverage(true, "COVERED", LocalDate.of(2027, 9, 5), 20_000), null, null, null);
    }
}
