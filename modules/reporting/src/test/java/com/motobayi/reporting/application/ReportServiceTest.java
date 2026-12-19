package com.motobayi.reporting.application;

import com.motobayi.reporting.application.port.ReportQueries;
import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.OrganizationType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReportServiceTest {

    /** 1 Ocak 00:30 Türkiye saati = 31 Aralık 21:30 UTC: ay sınırı Türkiye saatine göre hesaplanmalı. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-31T21:30:00Z"), ZoneOffset.UTC);
    private static final ReportScope DEALER = new ReportScope(OrganizationType.DEALER, UUID.randomUUID(), Set.of());

    private final FakeQueries queries = new FakeQueries();
    private final ReportService service = new ReportService(queries, CLOCK);

    @Test
    void monthWindowStartsInIstanbulTimeAndIsClamped() {
        assertThat(service.firstMonth(1)).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(service.firstMonth(12)).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(service.firstMonth(0)).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(service.firstMonth(500)).isEqualTo(LocalDate.of(2024, 2, 1));
    }

    @Test
    void warrantyRatesAreAmountAndCountBased() {
        queries.warranty = List.of(
                new ReportQueries.WarrantyMonth(LocalDate.of(2026, 11, 1), 3, 1, 1, 1, new BigDecimal("1000.00"), new BigDecimal("600.00"), 2.0),
                new ReportQueries.WarrantyMonth(LocalDate.of(2026, 12, 1), 1, 1, 0, 0, new BigDecimal("600.00"), new BigDecimal("600.00"), 1.0));

        var w = service.warranty(DEALER, 12);

        assertThat(w.decided()).isEqualTo(4);
        assertThat(w.claimedNet()).isEqualByComparingTo("1600");
        assertThat(w.approvedNet()).isEqualByComparingTo("1200");
        assertThat(w.approvalRate()).isEqualByComparingTo("0.75");
        assertThat(w.rejectionRate()).isEqualTo(0.25);
    }

    @Test
    void emptyDataGivesZerosNotErrors() {
        var w = service.warranty(DEALER, 12);
        assertThat(w.approvalRate()).isZero();
        assertThat(w.rejectionRate()).isZero();
        assertThat(service.service(DEALER, 12).laborPerWorkOrder()).isZero();
        assertThat(service.workOrders(DEALER).avgAgeDays()).isZero();
    }

    @Test
    void openWorkOrderAgeIsWeightedByCount() {
        queries.statuses = List.of(new ReportQueries.StatusCount("RECEIVED", 3, 1.0, 2.0),
                new ReportQueries.StatusCount("IN_PROGRESS", 1, 5.0, 5.0));
        var r = service.workOrders(DEALER);
        assertThat(r.open()).isEqualTo(4);
        assertThat(r.avgAgeDays()).isEqualTo(2.0);
    }

    @Test
    void turnoverComparesTheLastTwoFullMonths() {
        queries.turnover = List.of(new ReportQueries.TurnoverMonth(LocalDate.of(2026, 11, 1), new BigDecimal("100"), 2),
                new ReportQueries.TurnoverMonth(LocalDate.of(2026, 12, 1), new BigDecimal("250"), 3),
                new ReportQueries.TurnoverMonth(LocalDate.of(2027, 1, 1), new BigDecimal("10"), 1));
        var t = service.turnover(DEALER, 12);
        assertThat(t.net()).isEqualByComparingTo("360");
        assertThat(t.lastMonthNet()).isEqualByComparingTo("250");
        assertThat(t.previousMonthNet()).isEqualByComparingTo("100");
        assertThat(t.byOrganization()).isFalse();
    }

    @Test
    void onlyPlatformRefreshesManually() {
        assertThatThrownBy(() -> service.refresh(DEALER)).isInstanceOf(ForbiddenException.class);
        assertThat(service.refresh(new ReportScope(OrganizationType.PLATFORM, UUID.randomUUID(), Set.of()))).isTrue();
    }

    private static final class FakeQueries implements ReportQueries {
        List<WarrantyMonth> warranty = List.of();
        List<StatusCount> statuses = List.of();
        List<TurnoverMonth> turnover = List.of();

        public List<StatusCount> openWorkOrdersByStatus(ReportScope s) { return statuses; }
        public List<OrganizationCount> openWorkOrdersByDealer(ReportScope s) { return List.of(); }
        public List<AgedWorkOrder> oldestOpenWorkOrders(ReportScope s, int limit) { return List.of(); }
        public List<WarrantyMonth> warrantyByMonth(ReportScope s, LocalDate from) { return warranty; }
        public List<WarrantyByDealer> warrantyByDealer(ReportScope s, LocalDate from) { return List.of(); }
        public PendingClaims pendingClaims(ReportScope s) { return new PendingClaims(0, 0, 0); }
        public List<WarehouseValue> stockByWarehouse(ReportScope s) { return List.of(); }
        public List<GroupValue> stockByGroup(ReportScope s, int limit) { return List.of(); }
        public List<CriticalItem> criticalStock(ReportScope s) { return List.of(); }
        public List<TurnoverMonth> turnoverByMonth(ReportScope s, LocalDate from) { return turnover; }
        public List<TurnoverParty> turnoverTop(ReportScope s, LocalDate from, int limit) { return List.of(); }
        public List<ServiceMonth> serviceByMonth(ReportScope s, LocalDate from) { return List.of(); }
        public List<ServiceByDealer> serviceByDealer(ReportScope s, LocalDate from) { return List.of(); }
        public Instant refreshedAt() { return null; }
        public boolean refresh() { return true; }
    }
}
