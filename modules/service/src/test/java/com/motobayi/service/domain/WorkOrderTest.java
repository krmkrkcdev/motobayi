package com.motobayi.service.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkOrderTest {

    static final Instant NOW = Instant.parse("2026-12-19T09:00:00Z");
    static final BigDecimal VAT20 = new BigDecimal("20");

    final Vehicle vehicle = Vehicle.register("NMBK125N0RA000001", UUID.randomUUID(), UUID.randomUUID(), "34ABC123",
            LocalDate.of(2025, 5, 1), 8_000, UUID.randomUUID(), LocalDate.of(2026, 12, 19));
    final WorkOrder wo = WorkOrder.open("IE-1", UUID.randomUUID(), vehicle, UUID.randomUUID(), UUID.randomUUID(),
            "Frenler ses yapıyor", UUID.randomUUID(), NOW);

    WorkOrderLine labor(Payer payer) {
        return WorkOrderLine.labor(UUID.randomUUID(), "FREN-BAL", "Fren balatası değişimi", new BigDecimal("0.93"),
                Money.tl("950"), VAT20, payer);
    }

    WorkOrderLine part(Payer payer, boolean reserved) {
        WorkOrderLine line = WorkOrderLine.part(UUID.randomUUID(), "KA-FRE-001", "Ön balata", 2, Money.tl("450"), VAT20, payer, UUID.randomUUID());
        return reserved ? line.reserved(UUID.randomUUID()) : line;
    }

    @Test
    void happyPathFromReceptionToDelivery() {
        assertThat(wo.km()).isEqualTo(8_000);
        wo.addLine(labor(Payer.CUSTOMER));
        assertThat(wo.status()).isEqualTo(WorkOrderStatus.DIAGNOSIS);   // ilk satırla teşhise geçer
        wo.addLine(part(Payer.CUSTOMER, true));

        wo.requestCustomerApproval("Ön balatalar bitmiş");
        wo.recordCustomerApproval("Ahmet Bey, telefonla", NOW);
        assertThat(wo.status()).isEqualTo(WorkOrderStatus.IN_PROGRESS);

        wo.complete(NOW);
        wo.deliver();
        assertThat(wo.status()).isEqualTo(WorkOrderStatus.DELIVERED);
    }

    @Test
    void missingPartSendsToWaitingPartsUntilReserved() {
        WorkOrderLine unreserved = part(Payer.CUSTOMER, false);
        wo.addLine(unreserved);
        wo.requestCustomerApproval("Balata");
        wo.recordCustomerApproval("Müşteri, yüz yüze", NOW);
        assertThat(wo.status()).isEqualTo(WorkOrderStatus.WAITING_PARTS);
        assertThat(wo.resumeIfPartsReady()).isFalse();

        wo.replaceLine(unreserved.reserved(UUID.randomUUID()));
        assertThat(wo.resumeIfPartsReady()).isTrue();
        assertThat(wo.status()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
    }

    @Test
    void linesAreLockedAfterApprovalRequestUntilRevised() {
        wo.addLine(labor(Payer.CUSTOMER));
        wo.requestCustomerApproval("Teşhis");

        assertThatThrownBy(() -> wo.addLine(labor(Payer.CUSTOMER)))
                .isInstanceOf(DomainException.class).extracting("code").isEqualTo("work-order.lines-locked");

        wo.revise();
        wo.addLine(labor(Payer.WARRANTY));
        assertThat(wo.lines()).hasSize(2);
        assertThat(wo.customerApprovedBy()).isNull();
    }

    @Test
    void approvalNeedsLinesAndDiagnosis() {
        wo.startDiagnosis();
        assertThatThrownBy(() -> wo.requestCustomerApproval("x")).extracting("code").isEqualTo("work-order.no-lines");
        wo.addLine(labor(Payer.CUSTOMER));
        assertThatThrownBy(() -> wo.requestCustomerApproval(" ")).extracting("code").isEqualTo("work-order.diagnosis-required");
    }

    @Test
    void cannotSkipStepsOrCancelClosedOrder() {
        assertThatThrownBy(() -> wo.complete(NOW)).extracting("code").isEqualTo("work-order.invalid-transition");

        wo.addLine(labor(Payer.CUSTOMER));
        wo.requestCustomerApproval("Teşhis");
        wo.recordCustomerApproval("Müşteri", NOW);
        wo.complete(NOW);
        assertThatThrownBy(() -> wo.cancel("vazgeçti", NOW)).extracting("code").isEqualTo("work-order.invalid-transition");
    }

    @Test
    void totalsAreSplitByPayer() {
        wo.addLine(labor(Payer.CUSTOMER));            // 0,93 × 950 = 883,50 + KDV 176,70
        wo.addLine(part(Payer.WARRANTY, true));       // 2 × 450 = 900,00 + KDV 180,00
        wo.addLine(WorkOrderLine.labor(UUID.randomUUID(), "YIKAMA", "Yıkama", BigDecimal.ONE, Money.tl("100"), VAT20, Payer.DEALER));

        WorkOrderTotals t = wo.totals();
        assertThat(t.byPayer().get(Payer.CUSTOMER).gross()).isEqualTo(Money.tl("1060.20"));
        assertThat(t.byPayer().get(Payer.WARRANTY).parts()).isEqualTo(Money.tl("900.00"));
        assertThat(t.byPayer().get(Payer.DEALER).gross()).isEqualTo(Money.tl("120.00"));
        assertThat(t.total().gross()).isEqualTo(Money.tl("2260.20"));
    }
}
