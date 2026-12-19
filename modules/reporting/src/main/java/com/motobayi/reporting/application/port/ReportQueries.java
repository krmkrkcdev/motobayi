package com.motobayi.reporting.application.port;

import com.motobayi.reporting.application.ReportScope;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Rapor sorguları. Tümü salt okunur; kapsam filtresi sorgunun içindedir. */
public interface ReportQueries {

    // --- açık iş emirleri (anlık) ---
    record StatusCount(String status, long count, double avgAgeDays, double maxAgeDays) {
    }

    record OrganizationCount(UUID organizationId, String organizationName, long count) {
    }

    record AgedWorkOrder(UUID id, String number, String dealerName, String status, Instant createdAt, double ageDays) {
    }

    List<StatusCount> openWorkOrdersByStatus(ReportScope scope);

    List<OrganizationCount> openWorkOrdersByDealer(ReportScope scope);

    List<AgedWorkOrder> oldestOpenWorkOrders(ReportScope scope, int limit);

    // --- garanti (okuma modeli) ---
    record WarrantyMonth(LocalDate month, long claims, long approved, long partiallyApproved, long rejected, BigDecimal claimedNet,
                         BigDecimal approvedNet, Double avgDecisionDays) {
    }

    record WarrantyByDealer(UUID dealerId, String dealerName, long claims, long rejected, BigDecimal claimedNet, BigDecimal approvedNet) {
    }

    record PendingClaims(long submitted, long infoRequested, double avgWaitingDays) {
    }

    List<WarrantyMonth> warrantyByMonth(ReportScope scope, LocalDate from);

    List<WarrantyByDealer> warrantyByDealer(ReportScope scope, LocalDate from);

    PendingClaims pendingClaims(ReportScope scope);

    // --- stok (anlık) ---
    record WarehouseValue(UUID warehouseId, String organizationName, String code, String name, long parts, BigDecimal quantity,
                          BigDecimal value) {
    }

    record GroupValue(String groupName, BigDecimal quantity, BigDecimal value) {
    }

    record CriticalItem(UUID dealerId, String dealerName, String partCode, String partName, BigDecimal available, BigDecimal minimum) {
    }

    List<WarehouseValue> stockByWarehouse(ReportScope scope);

    List<GroupValue> stockByGroup(ReportScope scope, int limit);

    List<CriticalItem> criticalStock(ReportScope scope);

    // --- ciro (okuma modeli) ---
    record TurnoverMonth(LocalDate month, BigDecimal net, long invoices) {
    }

    record TurnoverParty(UUID id, String name, String kind, BigDecimal net, long invoices) {
    }

    List<TurnoverMonth> turnoverByMonth(ReportScope scope, LocalDate from);

    /** Platform için defter sahibine (organizasyona), diğerleri için cariye göre. */
    List<TurnoverParty> turnoverTop(ReportScope scope, LocalDate from, int limit);

    // --- servis verimliliği (okuma modeli) ---
    record ServiceMonth(LocalDate month, long workOrders, double avgLeadHours, BigDecimal laborHours, BigDecimal laborNet,
                        BigDecimal partNet) {
    }

    record ServiceByDealer(UUID dealerId, String dealerName, long workOrders, double avgLeadHours, BigDecimal laborHours,
                           BigDecimal laborNet, BigDecimal partNet, BigDecimal warrantyNet) {
    }

    List<ServiceMonth> serviceByMonth(ReportScope scope, LocalDate from);

    List<ServiceByDealer> serviceByDealer(ReportScope scope, LocalDate from);

    // --- yenileme ---
    Instant refreshedAt();

    /** Okuma modellerini yeniler. Başka bir örnek o anda yeniliyorsa hiçbir şey yapmaz ve false döner. */
    boolean refresh();
}
