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
            "Frenler ses yapıyor", ServiceRules.DEFAULT, UUID.randomUUID(), NOW);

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

        wo.requestApproval("Ön balatalar bitmiş", 0);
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
        wo.requestApproval("Balata", 0);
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
        wo.requestApproval("Teşhis", 0);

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
        assertThatThrownBy(() -> wo.requestApproval("x", 0)).extracting("code").isEqualTo("work-order.no-lines");
        wo.addLine(labor(Payer.CUSTOMER));
        assertThatThrownBy(() -> wo.requestApproval(" ", 0)).extracting("code").isEqualTo("work-order.diagnosis-required");
    }

    @Test
    void cannotSkipStepsOrCancelClosedOrder() {
        assertThatThrownBy(() -> wo.complete(NOW)).extracting("code").isEqualTo("work-order.invalid-transition");

        wo.addLine(labor(Payer.CUSTOMER));
        wo.requestApproval("Teşhis", 0);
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

    // --- ön onay ve fotoğraf (distribütör politikası) ---

    WorkOrder withRules(boolean preApproval, PhotoPolicy photos) {
        return WorkOrder.open("IE-2", UUID.randomUUID(), vehicle, UUID.randomUUID(), UUID.randomUUID(), "Motor ses yapıyor",
                new ServiceRules(preApproval, photos), UUID.randomUUID(), NOW);
    }

    @Test
    void warrantyLineGoesToDistributorFirstWhenPolicyRequiresPreApproval() {
        WorkOrder w = withRules(true, PhotoPolicy.OPTIONAL);
        w.addLine(labor(Payer.WARRANTY));
        w.requestApproval("Kavrama arızalı", 0);
        assertThat(w.status()).isEqualTo(WorkOrderStatus.AWAITING_DISTRIBUTOR_APPROVAL);

        UUID reviewer = UUID.randomUUID();
        w.approveByDistributor(reviewer, "Ayşe Demir", null, NOW);
        assertThat(w.status()).isEqualTo(WorkOrderStatus.AWAITING_CUSTOMER_APPROVAL);
        assertThat(w.distributorReview().approved()).isTrue();
        assertThat(w.distributorReview().reviewerId()).isEqualTo(reviewer);
    }

    @Test
    void paidOnlyWorkOrderSkipsDistributorEvenWhenPolicyRequiresPreApproval() {
        WorkOrder w = withRules(true, PhotoPolicy.OPTIONAL);
        w.addLine(labor(Payer.CUSTOMER));
        w.addLine(part(Payer.DEALER, true));
        w.requestApproval("Bakım", 0);
        assertThat(w.status()).isEqualTo(WorkOrderStatus.AWAITING_CUSTOMER_APPROVAL);
    }

    @Test
    void rejectionReturnsToDiagnosisWithReasonAndResubmitClearsIt() {
        WorkOrder w = withRules(true, PhotoPolicy.OPTIONAL);
        w.addLine(labor(Payer.WARRANTY));
        w.requestApproval("Kavrama", 0);

        assertThatThrownBy(() -> w.rejectByDistributor(UUID.randomUUID(), "Ayşe Demir", " ", NOW))
                .extracting("code").isEqualTo("work-order.reject-reason-required");
        w.rejectByDistributor(UUID.randomUUID(), "Ayşe Demir", "Kullanıcı hatası, garanti dışı", NOW);
        assertThat(w.status()).isEqualTo(WorkOrderStatus.DIAGNOSIS);
        assertThat(w.distributorReview().approved()).isFalse();
        assertThat(w.distributorReview().note()).isEqualTo("Kullanıcı hatası, garanti dışı");

        w.addLine(labor(Payer.CUSTOMER));             // teşhiste satırlar düzeltilebilir
        w.requestApproval("Kavrama, ücretli", 0);
        assertThat(w.distributorReview()).isNull();
    }

    @Test
    void reviseAfterDistributorApprovalRequiresNewApproval() {
        WorkOrder w = withRules(true, PhotoPolicy.OPTIONAL);
        w.addLine(labor(Payer.WARRANTY));
        w.requestApproval("Kavrama", 0);
        w.approveByDistributor(UUID.randomUUID(), "Ayşe Demir", "Uygun", NOW);
        w.revise();
        assertThat(w.status()).isEqualTo(WorkOrderStatus.DIAGNOSIS);
        assertThat(w.distributorReview()).isNull();
    }

    @Test
    void dealerCannotSkipDistributorDecision() {
        WorkOrder w = withRules(true, PhotoPolicy.OPTIONAL);
        w.addLine(labor(Payer.WARRANTY));
        w.requestApproval("Kavrama", 0);
        assertThatThrownBy(() -> w.recordCustomerApproval("Müşteri", NOW)).extracting("code").isEqualTo("work-order.invalid-transition");
        assertThatThrownBy(() -> w.addLine(labor(Payer.CUSTOMER))).extracting("code").isEqualTo("work-order.lines-locked");
    }

    @Test
    void photoPolicyIsEnforced() {
        WorkOrder required = withRules(false, PhotoPolicy.REQUIRED);
        required.addLine(labor(Payer.CUSTOMER));
        assertThatThrownBy(() -> required.requestApproval("Teşhis", 0)).extracting("code").isEqualTo("work-order.photo-required");
        required.requestApproval("Teşhis", 1);
        assertThatThrownBy(required::requirePhotoRemovable).extracting("code").isEqualTo("work-order.photo-locked");
        required.requirePhotoAddable();               // onaydan sonra da eklenebilir (ör. onarım sonrası)

        WorkOrder none = withRules(false, PhotoPolicy.NONE);
        assertThatThrownBy(none::requirePhotoAddable).extracting("code").isEqualTo("work-order.photos-disabled");
    }
}
