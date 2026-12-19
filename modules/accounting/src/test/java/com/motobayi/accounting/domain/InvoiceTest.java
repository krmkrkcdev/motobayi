package com.motobayi.accounting.domain;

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

class InvoiceTest {

    static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");
    static final LocalDate TODAY = LocalDate.parse("2026-12-19");
    static final UUID DEALER = UUID.randomUUID();
    static final UUID DISTRIBUTOR = UUID.randomUUID();

    @Test
    void totalsAreSumOfRoundedLines() {
        // 3 × 33,333 → 100,00 net (birim fiyat kuruşa yuvarlanır: 33,33 × 3 = 99,99); KDV satır satır yuvarlanır.
        Invoice i = draft(line("Filtre", "3", "33.333", "20"), line("İşçilik", "1.5", "800", "20"));
        assertThat(i.net()).isEqualTo(Money.tl("1299.99"));
        assertThat(i.vat()).isEqualTo(Money.tl("260.00"));
        assertThat(i.gross()).isEqualTo(Money.tl("1559.99"));
        assertThat(i.open()).isEqualTo(Money.tl("0"));   // taslağın açığı yoktur
        assertThat(i.paymentStatus()).isNull();
    }

    @Test
    void draftNeedsLinesAndValidTerm() {
        assertThatThrownBy(() -> draft()).hasMessageContaining("en az bir satır");
        assertThatThrownBy(() -> Invoice.draft(DEALER, InvoiceType.SALES, cp(), Invoice.Source.MANUAL, List.of(line("A", "1", "1", "20")),
                400, null, null, NOW)).extracting(e -> ((DomainException) e).code()).isEqualTo("invoice.invalid-term");
        assertThatThrownBy(() -> line("A", "0", "1", "20")).extracting(e -> ((DomainException) e).code())
                .isEqualTo("invoice.invalid-quantity");
        assertThatThrownBy(() -> Invoice.draft(DEALER, InvoiceType.SALES_RETURN, cp(), Invoice.Source.MANUAL,
                List.of(line("A", "1", "1", "20")), 0, null, null, NOW)).extracting(e -> ((DomainException) e).code())
                .isEqualTo("invoice.return-from-invoice");
    }

    @Test
    void issuedInvoiceIsImmutableAndGetsNumberAndDueDate() {
        Invoice i = draft(line("A", "1", "100", "20"));
        i.editTerms(30, "not");
        i.issue("SF-2026-000001", TODAY, UUID.randomUUID(), NOW);

        assertThat(i.number()).isEqualTo("SF-2026-000001");
        assertThat(i.dueDate()).isEqualTo(TODAY.plusDays(30));
        assertThat(i.paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThatThrownBy(() -> i.editTerms(10, null)).extracting(e -> ((DomainException) e).code()).isEqualTo("invoice.not-draft");
        assertThatThrownBy(() -> i.issue("SF-2", TODAY, null, NOW)).extracting(e -> ((DomainException) e).code())
                .isEqualTo("invoice.not-draft");
    }

    @Test
    void draftFromEventKeepsItsLinesButTermsCanChange() {
        Invoice i = Invoice.draft(DEALER, InvoiceType.SALES, cp(), new Invoice.Source(SourceType.WORK_ORDER, UUID.randomUUID(), "IE-1"),
                List.of(line("A", "1", "100", "20")), 0, null, null, NOW);
        assertThatThrownBy(() -> i.edit(cp(), List.of(line("B", "1", "1", "20")), 0, null))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("invoice.source-locked");
        assertThatThrownBy(i::requireDeletable).extracting(e -> ((DomainException) e).code()).isEqualTo("invoice.source-locked");
        i.editTerms(15, "Peşin değil");
        assertThat(i.paymentTermDays()).isEqualTo(15);
    }

    @Test
    void paymentsCloseTheInvoiceButNeverBeyondOpenAmount() {
        Invoice i = issued(line("A", "1", "1000", "20"));   // 1.200,00
        i.allocate(Money.tl("200"));
        assertThat(i.paymentStatus()).isEqualTo(PaymentStatus.PARTIAL);
        assertThat(i.open()).isEqualTo(Money.tl("1000"));
        assertThatThrownBy(() -> i.allocate(Money.tl("1000.01"))).extracting(e -> ((DomainException) e).code())
                .isEqualTo("payment.over-allocation");
        i.allocate(Money.tl("1000"));
        assertThat(i.paymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(i.overdue(TODAY.plusDays(100))).isFalse();
    }

    @Test
    void overdueWhenOpenAfterDueDate() {
        Invoice i = issued(line("A", "1", "100", "20"));
        assertThat(i.overdue(TODAY.plusDays(30))).isFalse();
        assertThat(i.overdue(TODAY.plusDays(31))).isTrue();
    }

    @Test
    void returnReducesOpenAmountAndTracksReturnedQuantities() {
        Invoice i = issued(line("Filtre", "4", "100", "20"), line("Yağ", "2", "50", "20"));   // 480 + 120 = 600
        UUID filter = i.lines().get(0).id();

        Invoice r = i.createReturn(Map.of(filter, new BigDecimal("1")), "SIF-1", TODAY, "Hatalı parça", null, NOW);

        assertThat(r.type()).isEqualTo(InvoiceType.SALES_RETURN);
        assertThat(r.issued()).isTrue();
        assertThat(r.gross()).isEqualTo(Money.tl("120"));
        assertThat(r.originalInvoiceId()).isEqualTo(i.id());
        assertThat(r.lines().getFirst().sourceLineId()).isEqualTo(filter);
        assertThat(i.returned()).isEqualTo(Money.tl("120"));
        assertThat(i.open()).isEqualTo(Money.tl("480"));
        assertThat(i.paymentStatus()).isEqualTo(PaymentStatus.PARTIAL);
        assertThat(i.lines().get(0).returnable()).isEqualByComparingTo("3");

        assertThatThrownBy(() -> i.createReturn(Map.of(filter, new BigDecimal("4")), "SIF-2", TODAY, null, null, NOW))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("invoice.return-exceeds");
        assertThatThrownBy(() -> i.createReturn(Map.of(UUID.randomUUID(), BigDecimal.ONE), "SIF-2", TODAY, null, null, NOW))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("invoice.unknown-line");
        assertThatThrownBy(() -> r.createReturn(Map.of(r.lines().getFirst().id(), BigDecimal.ONE), "X", TODAY, null, null, NOW))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("invoice.return-of-return");
        assertThatThrownBy(() -> r.allocate(Money.tl("1"))).extracting(e -> ((DomainException) e).code())
                .isEqualTo("payment.return-invoice");
    }

    @Test
    void mirrorIsOppositeTypeIssuedAndLinkedBothWays() {
        Invoice sale = issued(line("Garanti işçilik", "1", "1000", "20"));
        UUID dealerAccountAtDistributor = UUID.randomUUID();

        Invoice mirror = Invoice.mirrorOf(sale, DISTRIBUTOR, new Invoice.Counterparty(dealerAccountAtDistributor, "Kadıköy Motor", null, DEALER),
                "AF-2026-000002", null, NOW);

        assertThat(mirror.type()).isEqualTo(InvoiceType.PURCHASE);
        assertThat(mirror.ownerId()).isEqualTo(DISTRIBUTOR);
        assertThat(mirror.issued()).isTrue();
        assertThat(mirror.mirror()).isTrue();
        assertThat(mirror.gross()).isEqualTo(sale.gross());
        assertThat(mirror.counterpartInvoiceId()).isEqualTo(sale.id());
        assertThat(mirror.counterpartNumber()).isEqualTo(sale.number());
        assertThat(sale.counterpartInvoiceId()).isEqualTo(mirror.id());
        assertThat(sale.pairLinesWith(mirror)).containsEntry(sale.lines().getFirst().id(), mirror.lines().getFirst().id());
        assertThat(mirror.pairLinesWith(sale)).containsEntry(mirror.lines().getFirst().id(), sale.lines().getFirst().id());
        assertThatThrownBy(() -> Invoice.mirrorOf(sale, DISTRIBUTOR, mirror.counterparty(), "AF-3", null, NOW))
                .extracting(e -> ((DomainException) e).code()).isEqualTo("invoice.already-mirrored");
    }

    @Test
    void typesKnowTheirMirrorReturnAndLedgerSide() {
        assertThat(InvoiceType.SALES.mirror()).isEqualTo(InvoiceType.PURCHASE);
        assertThat(InvoiceType.SALES_RETURN.mirror()).isEqualTo(InvoiceType.PURCHASE_RETURN);
        assertThat(InvoiceType.PURCHASE.returnType()).isEqualTo(InvoiceType.PURCHASE_RETURN);
        assertThat(InvoiceType.SALES.receivable()).isTrue();
        assertThat(InvoiceType.PURCHASE_RETURN.receivable()).isTrue();
        assertThat(InvoiceType.PURCHASE.receivable()).isFalse();
        assertThat(InvoiceType.SALES_RETURN.receivable()).isFalse();
    }

    @Test
    void ledgerEntrySideFollowsInvoiceType() {
        Invoice sale = issued(line("A", "1", "100", "20"));
        LedgerEntry e = LedgerEntry.forInvoice(sale, NOW);
        assertThat(e.debit()).isEqualTo(Money.tl("120"));
        assertThat(e.credit()).isEqualTo(Money.tl("0"));
        Invoice ret = sale.createReturn(Map.of(sale.lines().getFirst().id(), BigDecimal.ONE), "SIF-1", TODAY, null, null, NOW);
        LedgerEntry r = LedgerEntry.forInvoice(ret, NOW);
        assertThat(r.credit()).isEqualTo(Money.tl("120"));
    }

    // --- yardımcılar ---

    static Invoice.Counterparty cp() {
        return new Invoice.Counterparty(UUID.randomUUID(), "Ahmet Demir", null, null);
    }

    static InvoiceLine line(String name, String qty, String price, String vat) {
        return InvoiceLine.of(null, name, new BigDecimal(qty), Money.tl(price), new BigDecimal(vat), null);
    }

    static Invoice draft(InvoiceLine... lines) {
        return Invoice.draft(DEALER, InvoiceType.SALES, cp(), Invoice.Source.MANUAL, List.of(lines), 30, null, null, NOW);
    }

    static Invoice issued(InvoiceLine... lines) {
        Invoice i = draft(lines);
        i.issue("SF-2026-000001", TODAY, UUID.randomUUID(), NOW);
        return i;
    }
}
