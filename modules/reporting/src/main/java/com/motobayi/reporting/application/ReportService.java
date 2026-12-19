package com.motobayi.reporting.application;

import com.motobayi.reporting.application.port.ReportQueries;
import com.motobayi.reporting.application.port.ReportQueries.*;
import com.motobayi.shared.domain.ForbiddenException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Raporları bir araya getirir. Her rapor tek istekte dönen bir "pano"dur: özet sayılar + grafik serileri + tablo.
 * Oranlar (onay oranı, doluluk) burada hesaplanır; SQL yalnızca toplar.
 */
@Service
public class ReportService {

    /** Ay serilerinde boş ayları da göstermek için zaman dilimi; iş takvimi Türkiye saatine göre. */
    private static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    private final ReportQueries queries;
    private final Clock clock;

    public ReportService(ReportQueries queries, Clock clock) {
        this.queries = queries;
        this.clock = clock;
    }

    public record Freshness(Instant refreshedAt) {
    }

    public record WorkOrders(long open, double avgAgeDays, List<StatusCount> byStatus, List<OrganizationCount> byDealer,
                             List<AgedWorkOrder> oldest) {
    }

    public record Warranty(long decided, BigDecimal claimedNet, BigDecimal approvedNet, BigDecimal approvalRate, double rejectionRate,
                           PendingClaims pending, List<WarrantyMonth> byMonth, List<WarrantyByDealer> byDealer, Freshness freshness) {
    }

    public record Stock(BigDecimal value, BigDecimal quantity, long criticalCount, List<WarehouseValue> byWarehouse,
                        List<GroupValue> byGroup, List<CriticalItem> critical) {
    }

    public record Turnover(BigDecimal net, long invoices, BigDecimal lastMonthNet, BigDecimal previousMonthNet, List<TurnoverMonth> byMonth,
                           List<TurnoverParty> top, boolean byOrganization, Freshness freshness) {
    }

    public record ServiceEfficiency(long workOrders, double avgLeadHours, BigDecimal laborHours, BigDecimal laborPerWorkOrder,
                                    List<ServiceMonth> byMonth, List<ServiceByDealer> byDealer, Freshness freshness) {
    }

    public WorkOrders workOrders(ReportScope scope) {
        List<StatusCount> byStatus = queries.openWorkOrdersByStatus(scope);
        long open = byStatus.stream().mapToLong(StatusCount::count).sum();
        double avgAge = open == 0 ? 0 : byStatus.stream().mapToDouble(s -> s.avgAgeDays() * s.count()).sum() / open;
        return new WorkOrders(open, avgAge, byStatus, queries.openWorkOrdersByDealer(scope), queries.oldestOpenWorkOrders(scope, 10));
    }

    public Warranty warranty(ReportScope scope, int months) {
        LocalDate from = firstMonth(months);
        List<WarrantyMonth> byMonth = queries.warrantyByMonth(scope, from);
        long decided = byMonth.stream().mapToLong(WarrantyMonth::claims).sum();
        long rejected = byMonth.stream().mapToLong(WarrantyMonth::rejected).sum();
        BigDecimal claimed = sum(byMonth.stream().map(WarrantyMonth::claimedNet).toList());
        BigDecimal approved = sum(byMonth.stream().map(WarrantyMonth::approvedNet).toList());
        return new Warranty(decided, claimed, approved, ratio(approved, claimed), decided == 0 ? 0 : (double) rejected / decided,
                queries.pendingClaims(scope), byMonth, queries.warrantyByDealer(scope, from), freshness());
    }

    public Stock stock(ReportScope scope) {
        List<WarehouseValue> byWarehouse = queries.stockByWarehouse(scope);
        List<CriticalItem> critical = queries.criticalStock(scope);
        return new Stock(sum(byWarehouse.stream().map(WarehouseValue::value).toList()),
                sum(byWarehouse.stream().map(WarehouseValue::quantity).toList()), critical.size(), byWarehouse,
                queries.stockByGroup(scope, 12), critical);
    }

    public Turnover turnover(ReportScope scope, int months) {
        LocalDate from = firstMonth(months);
        List<TurnoverMonth> byMonth = queries.turnoverByMonth(scope, from);
        LocalDate thisMonth = firstMonth(1);
        return new Turnover(sum(byMonth.stream().map(TurnoverMonth::net).toList()), byMonth.stream().mapToLong(TurnoverMonth::invoices).sum(),
                netOf(byMonth, thisMonth.minusMonths(1)), netOf(byMonth, thisMonth.minusMonths(2)), byMonth,
                queries.turnoverTop(scope, from, 10), scope.platform(), freshness());
    }

    public ServiceEfficiency service(ReportScope scope, int months) {
        LocalDate from = firstMonth(months);
        List<ServiceMonth> byMonth = queries.serviceByMonth(scope, from);
        long n = byMonth.stream().mapToLong(ServiceMonth::workOrders).sum();
        double lead = n == 0 ? 0 : byMonth.stream().mapToDouble(m -> m.avgLeadHours() * m.workOrders()).sum() / n;
        BigDecimal hours = sum(byMonth.stream().map(ServiceMonth::laborHours).toList());
        BigDecimal labor = sum(byMonth.stream().map(ServiceMonth::laborNet).toList());
        BigDecimal perWo = n == 0 ? BigDecimal.ZERO : labor.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
        return new ServiceEfficiency(n, lead, hours, perWo, byMonth, queries.serviceByDealer(scope, from), freshness());
    }

    /** Elle yenileme: yalnızca platform (yük kontrolü). Diğerleri zamanlanmış yenilemeyi bekler. */
    public boolean refresh(ReportScope scope) {
        if (!scope.platform()) throw new ForbiddenException("report.platform-only", "Raporları elle yalnızca platform yöneticisi yenileyebilir");
        return queries.refresh();
    }

    public Freshness freshness() {
        return new Freshness(queries.refreshedAt());
    }

    /** {@code months} ay geriye: bu ay dahil. 12 → 11 ay önceki ayın ilk günü. 1 ile 36 arasına sıkıştırılır. */
    LocalDate firstMonth(int months) {
        int m = Math.clamp(months, 1, 36);
        return LocalDate.now(clock.withZone(ZONE)).withDayOfMonth(1).minusMonths(m - 1L);
    }

    private static BigDecimal netOf(List<TurnoverMonth> months, LocalDate month) {
        return months.stream().filter(m -> m.month().equals(month)).map(TurnoverMonth::net).findFirst().orElse(BigDecimal.ZERO);
    }

    private static BigDecimal sum(List<BigDecimal> values) {
        return values.stream().filter(v -> v != null).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Oran, 4 hane: 0.8125 = %81,25. Payda sıfırsa sıfır. */
    static BigDecimal ratio(BigDecimal part, BigDecimal whole) {
        return whole.signum() == 0 ? BigDecimal.ZERO : part.divide(whole, 4, RoundingMode.HALF_UP);
    }
}
